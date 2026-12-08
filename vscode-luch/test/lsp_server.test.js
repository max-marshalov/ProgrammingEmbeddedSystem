// Headless LSP integration test for vscode-luch (no VS Code required).
// Forks the server with --node-ipc and speaks LSP over the Node IPC channel.
'use strict';

const assert = require('node:assert');
const { fork } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { pathToFileURL } = require('node:url');

const scriptDir = __dirname;
const repoRoot = path.join(scriptDir, '..', '..');
const jar = path.join(repoRoot, 'compiler', 'target', 'compiler-0.1.0-SNAPSHOT.jar');

if (!fs.existsSync(jar)) {
  console.log('SKIP: Compiler JAR not found. Build first: cd compiler && ./mvnw package');
  process.exit(0);
}

const serverPath = path.join(scriptDir, '..', 'client', 'server.js');
const config = { compilerJar: jar, llvmBin: '', runtimeDir: '', profile: 'flash', diagnosticEnabled: true };

class LspClient {
  constructor() {
    this.nextId = 1;
    this.pending = new Map();
    this.notificationHandlers = [];
    this.child = fork(serverPath, ['--node-ipc'], { stdio: ['inherit', 'inherit', 'inherit', 'ipc'] });
    this.child.on('message', (msg) => this.onMessage(msg));
    this.child.on('exit', (code) => {
      for (const { reject, timer } of this.pending.values()) {
        clearTimeout(timer);
        reject(new Error(`server exited with code ${code}`));
      }
      this.pending.clear();
    });
  }

  onMessage(msg) {
    if (msg.id !== undefined && msg.method) {
      if (msg.method === 'workspace/configuration') {
        const result = msg.params.items.map((item) => (item.section === 'luch' ? config : null));
        this.send({ jsonrpc: '2.0', id: msg.id, result });
      } else {
        this.send({ jsonrpc: '2.0', id: msg.id, result: null });
      }
      return;
    }
    if (msg.id !== undefined) {
      const pending = this.pending.get(msg.id);
      if (!pending) return;
      this.pending.delete(msg.id);
      clearTimeout(pending.timer);
      if (msg.error) pending.reject(new Error(`${pending.method}: ${msg.error.message}`));
      else pending.resolve(msg.result);
      return;
    }
    for (const handler of [...this.notificationHandlers]) handler(msg);
  }

  send(msg) { this.child.send(msg); }

  request(method, params, timeoutMs = 20000) {
    const id = this.nextId++;
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        this.pending.delete(id);
        reject(new Error(`timeout waiting for ${method}`));
      }, timeoutMs);
      this.pending.set(id, { resolve, reject, timer, method });
      this.send({ jsonrpc: '2.0', id, method, params });
    });
  }

  notify(method, params) { this.send({ jsonrpc: '2.0', method, params }); }

  async openLuch(uri, text, version = 1) {
    this.notify('textDocument/didOpen', { textDocument: { uri, languageId: 'luch', version, text } });
  }

  async changeLuch(uri, text, version) {
    this.notify('textDocument/didChange', {
      textDocument: { uri, version },
      contentChanges: [{ text }]
    });
  }

  waitForDiagnostics(uri, timeoutMs = 40000) {
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        this.notificationHandlers = this.notificationHandlers.filter((h) => h !== handler);
        reject(new Error(`timeout waiting for publishDiagnostics for ${uri}`));
      }, timeoutMs);
      const handler = (msg) => {
        if (msg.method === 'textDocument/publishDiagnostics' && msg.params.uri === uri) {
          clearTimeout(timer);
          this.notificationHandlers = this.notificationHandlers.filter((h) => h !== handler);
          resolve(msg.params.diagnostics);
        }
      };
      this.notificationHandlers.push(handler);
    });
  }

  async stop() {
    try { await this.request('shutdown', null, 5000); } catch (_) { /* already gone */ }
    this.notify('exit');
    this.child.kill();
  }
}

let passed = 0;
let failed = 0;
const results = [];
function record(name, error) {
  if (error) { failed++; results.push(`[FAIL] ${name}: ${error.message}`); }
  else { passed++; results.push(`[OK] ${name}`); }
}

async function main() {
  const client = new LspClient();
  const projectDir = fs.mkdtempSync(path.join(os.tmpdir(), 'luch-lsp-test-'));
  fs.writeFileSync(path.join(projectDir, 'shared.luch'), 'pub fn answer() -> u32 { return 42; }\n');
  const mainUri = pathToFileURL(path.join(projectDir, 'main.luch')).href;
  const validUri = pathToFileURL(path.join(projectDir, 'valid.luch')).href;

  try {
    const init = await client.request('initialize', {
      processId: process.pid,
      rootUri: null,
      capabilities: {},
      workspaceFolders: null
    });
    record('initialize', init.capabilities && init.capabilities.textDocumentSync ? null : new Error('no textDocumentSync capability'));
    record('no executeCommandProvider (client registers the command itself)', init.capabilities && !init.capabilities.executeCommandProvider ? null : new Error('executeCommandProvider collides with the client-side command'));
    client.notify('initialized', {});

    client.openLuch(validUri, fs.readFileSync(path.join(scriptDir, 'valid_main.luch'), 'utf8'));
    const validDiags = await client.waitForDiagnostics(validUri);
    record('valid document: no diagnostics', validDiags.length === 0 ? null : new Error(`expected 0 diagnostics, got ${JSON.stringify(validDiags)}`));

    client.openLuch(mainUri, 'import shared;\nfn main() {\n    let x: u32 = shared.answer();\n    return;\n}\n');
    const importDiags = await client.waitForDiagnostics(mainUri);
    record('unsaved document with import resolves', importDiags.length === 0 ? null : new Error(`expected 0 diagnostics, got ${JSON.stringify(importDiags)}`));

    await client.changeLuch(mainUri, 'import missing;\nfn main() {\n    return;\n}\n', 2);
    const brokenImportDiags = await client.waitForDiagnostics(mainUri);
    const broken = brokenImportDiags[0];
    record('broken import: diagnostic reported', brokenImportDiags.length > 0 ? null : new Error('expected diagnostics for missing module'));
    record('broken import: LSP Error severity', broken && broken.severity === 1 ? null : new Error(`expected severity 1, got ${JSON.stringify(brokenImportDiags)}`));
    record('broken import: real project path in message', broken && broken.message.includes(projectDir) ? null : new Error(`message has no project path: ${broken && broken.message}`));

    await client.changeLuch(mainUri, 'fn main() {\n    let n: i32 = 0\n    return;\n}\n', 3);
    const syntaxDiags = await client.waitForDiagnostics(mainUri);
    const syntax = syntaxDiags[0];
    record('syntax error: SYNTAX_ERROR code', syntax && syntax.code === 'SYNTAX_ERROR' ? null : new Error(`expected SYNTAX_ERROR, got ${JSON.stringify(syntaxDiags)}`));
    record('syntax error: LSP Error severity', syntax && syntax.severity === 1 ? null : new Error(`expected severity 1, got ${JSON.stringify(syntaxDiags)}`));
  } catch (error) {
    record('scenario run', error);
  } finally {
    await client.stop();
    try { fs.rmSync(projectDir, { recursive: true, force: true }); } catch (_) { /* best effort */ }
  }

  for (const line of results) console.log(line);
  console.log(`\nPassed: ${passed}, Failed: ${failed}`);
  if (failed > 0) process.exit(1);
}

main();
