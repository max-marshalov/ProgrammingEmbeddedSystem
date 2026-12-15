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
const defaultConfig = { compilerJar: jar, llvmBin: '', runtimeDir: '', profile: 'flash', diagnosticEnabled: true };

class LspClient {
  constructor(options = {}) {
    this.config = options.config || defaultConfig;
    this.nextId = 1;
    this.pending = new Map();
    this.notificationHandlers = [];
    this.serverRequests = [];
    this.diagnosticsEvents = [];
    const forkOptions = { stdio: ['inherit', 'inherit', 'inherit', 'ipc'] };
    if (options.env) forkOptions.env = options.env;
    this.child = fork(serverPath, ['--node-ipc'], forkOptions);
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
        const result = msg.params.items.map((item) => (item.section === 'luch' ? this.config : null));
        this.send({ jsonrpc: '2.0', id: msg.id, result });
      } else {
        this.serverRequests.push(msg);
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
    if (msg.method === 'textDocument/publishDiagnostics') this.diagnosticsEvents.push(msg.params);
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

async function checkMissingJava() {
  const emptyPath = fs.mkdtempSync(path.join(os.tmpdir(), 'luch-empty-path-'));
  const projectDir = fs.mkdtempSync(path.join(os.tmpdir(), 'luch-nojava-test-'));
  const jarPath = path.join(projectDir, 'dummy.jar');
  fs.writeFileSync(jarPath, '');
  const uri = pathToFileURL(path.join(projectDir, 'bad.luch')).href;
  const noJavaClient = new LspClient({
    config: { ...defaultConfig, compilerJar: jarPath },
    env: { ...process.env, PATH: emptyPath }
  });
  try {
    await noJavaClient.request('initialize', { processId: process.pid, rootUri: null, capabilities: {}, workspaceFolders: null });
    noJavaClient.notify('initialized', {});
    noJavaClient.openLuch(uri, 'fn main() {\n    let x: u8 = ;\n}\n');
    const firstDiags = await noJavaClient.waitForDiagnostics(uri);
    record('missing java: check completes with no diagnostics', firstDiags.length === 0 ? null : new Error(`expected 0 diagnostics, got ${JSON.stringify(firstDiags)}`));
    const errors = () => noJavaClient.serverRequests.filter((r) => r.method === 'window/showMessageRequest' && r.params.type === 1 && /java/i.test(r.params.message));
    record('missing java: error reported to the user', errors().length === 1 ? null : new Error(`expected one error message, got ${JSON.stringify(noJavaClient.serverRequests)}`));
    const secondPromise = noJavaClient.waitForDiagnostics(uri);
    await noJavaClient.request('workspace/executeCommand', { command: 'vscode-luch.checkFile', arguments: [{ textDocument: { uri } }] });
    await secondPromise;
    record('missing java: error is not repeated in the session', errors().length === 1 ? null : new Error(`expected still one error message, got ${errors().length}`));
  } catch (error) {
    record('missing java scenario', error);
  } finally {
    await noJavaClient.stop();
    try { fs.rmSync(emptyPath, { recursive: true, force: true }); } catch (_) { /* best effort */ }
    try { fs.rmSync(projectDir, { recursive: true, force: true }); } catch (_) { /* best effort */ }
  }
}

// Minimal slow compiler-jar fixture: SlowJava.java writes `java-started` next to
// args[0], sleeps 1s, prints a parseable diagnostic for args[0] and exits 1.
// Built with: javac --release 8 SlowJava.java && jar cfm slow-java.jar manifest.mf SlowJava.class
const slowJavaJarBase64 = [
  'UEsDBAoAAAgAAGucjl0AAAAAAAAAAAAAAAAJAAQATUVUQS1JTkYv/soAAFBLAwQUAAgICABrnI5dAAAAAAAAAAAAAAAAFAAA',
  'AE1FVEEtSU5GL01BTklGRVNULk1G803My0xLLS7RDUstKs7Mz7NSMNQz4OXyTczM03XOSSwutlIIzskv90osS+Tlci5KTSxJ',
  'TdF1qrRSMDLVM9Az1TNU0HAsSs5Q8MnMK63Q5OXi5QIAUEsHCJCa3U9UAAAAUgAAAFBLAwQUAAgICABrnI5dAAAAAAAAAAAA',
  'AAAADgAAAFNsb3dKYXZhLmNsYXNzdZPrThNRFIW/TaedMgyC5eYFtIBKy62CeGsRBQSENEAoQZEYM7QnOKSdNtPh4mPpj5ZI',
  '4gP4JD6FMTPIzcD5dc7Za6+1zt77/Prz4ycwwZJBAyEdzSRMRGjdtfatVNFydlIr27sq7wmRSduxvSkhlEhu6EQFMwDZ5dS8',
  'XVQGOoaf3SR0JLLn+TnPtZ2dTHLDRzSb3KBFaN5R3qrlKsfzc4XWRDJ7kS0T5eY/gZGqZ7meKvjpbb5Au9CfuIy+Tq7TpItb',
  'QnPeVZanltXBiVwokfwYJlih3wbd9OjcM7lP/NLT17+4yioI4WpRqYqgJZaSG4300a/zwOQhjy7Bc1+rnioJIeW6QseZxVXX',
  'dryc5yqrlNFJCF3/253Zs4sF5RoMEIoyJES35tbWVtY+xf2rEZNRUkLEqlSUUxBGrqpv9hrSTJQxYSA9lh5Lx3Oby+vTHz4H',
  '5Ol40fJUPF8uVeyicuPKdcuBhScmEzwVol75hEloP+3PRUmD57zQeWmS9rvedsV7Bb3in4qOQR+TJq+YEjR1aHt+ORf9SXoj',
  'RHPF8sGStW8J2my5oISWrO2o5b3StnLXrW2/Z1rJsh2hM7F1VbcFY+4wryqeXXaqOgundgLUWUQwcuU9N69OxqD5VHbUx9LL',
  'axqCoWhA/H+AMA30IAgQHqwj3wBhBoKwv29klrc0BNAqWkCxcIy+ORgar9OY9bdDNcxYa51YjY737dw+4u53eo8Z2KyTjA3W',
  'GB4MjdcYjj2uMVxjvMYz7YjMudgdIv6w0oRGN2H6iDCDzjxR5gANYR7hXeB+8S9QSwcIzkrn2VoCAADZAwAAUEsBAgoACgAA',
  'CAAAa5yOXQAAAAAAAAAAAAAAAAkABAAAAAAAAAAAAAAAAAAAAE1FVEEtSU5GL/7KAABQSwECFAAUAAgICABrnI5dkJrdT1QA',
  'AABSAAAAFAAAAAAAAAAAAAAAAAArAAAATUVUQS1JTkYvTUFOSUZFU1QuTUZQSwECFAAUAAgICABrnI5dzkrn2VoCAADZAwAA',
  'DgAAAAAAAAAAAAAAAADBAAAAU2xvd0phdmEuY2xhc3NQSwUGAAAAAAMAAwC5AAAAVwMAAAAA'
].join('');

async function checkInFlightSuppression() {
  const projectDir = fs.mkdtempSync(path.join(os.tmpdir(), 'luch-inflight-test-'));
  const marker = path.join(projectDir, 'java-started');
  const jarPath = path.join(projectDir, 'slow-java.jar');
  fs.writeFileSync(jarPath, Buffer.from(slowJavaJarBase64, 'base64'));
  const uri = pathToFileURL(path.join(projectDir, 'slow.luch')).href;
  const slowClient = new LspClient({
    config: { ...defaultConfig, compilerJar: jarPath }
  });
  try {
    await slowClient.request('initialize', { processId: process.pid, rootUri: null, capabilities: {}, workspaceFolders: null });
    slowClient.notify('initialized', {});
    slowClient.openLuch(uri, 'fn main() {\n    let x: u8 = ;\n}\n');
    const startedAt = Date.now();
    while (!fs.existsSync(marker) && Date.now() - startedAt < 5000) {
      await new Promise((resolve) => setTimeout(resolve, 20));
    }
    if (!fs.existsSync(marker)) throw new Error('fake java did not start');
    const clearedPromise = slowClient.waitForDiagnostics(uri);
    slowClient.notify('workspace/didChangeConfiguration', { settings: { luch: { ...defaultConfig, diagnosticEnabled: false } } });
    const cleared = await clearedPromise;
    record('in-flight check: disabling clears diagnostics immediately', cleared.length === 0 ? null : new Error(`expected empty diagnostics, got ${JSON.stringify(cleared)}`));
    await new Promise((resolve) => setTimeout(resolve, 1400));
    const nonEmpty = slowClient.diagnosticsEvents.filter((event) => event.uri === uri && event.diagnostics.length > 0);
    record('in-flight check: stale result is not published after disabling', nonEmpty.length === 0 ? null : new Error(`stale diagnostics published: ${JSON.stringify(nonEmpty)}`));
  } catch (error) {
    record('in-flight check scenario', error);
  } finally {
    await slowClient.stop();
    try { fs.rmSync(projectDir, { recursive: true, force: true }); } catch (_) { /* best effort */ }
  }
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

    const clearedPromise = client.waitForDiagnostics(mainUri);
    client.notify('workspace/didChangeConfiguration', { settings: { luch: { ...defaultConfig, diagnosticEnabled: false } } });
    const clearedDiags = await clearedPromise;
    record('diagnosticEnabled=false clears published diagnostics without editing', clearedDiags.length === 0 ? null : new Error(`expected empty diagnostics, got ${JSON.stringify(clearedDiags)}`));

    const restoredPromise = client.waitForDiagnostics(mainUri);
    client.notify('workspace/didChangeConfiguration', { settings: { luch: { ...defaultConfig, diagnosticEnabled: true } } });
    const restoredDiags = await restoredPromise;
    record('diagnosticEnabled=true revalidates open documents without editing', restoredDiags.length > 0 && restoredDiags[0].code === 'SYNTAX_ERROR' ? null : new Error(`expected SYNTAX_ERROR diagnostics, got ${JSON.stringify(restoredDiags)}`));
  } catch (error) {
    record('scenario run', error);
  } finally {
    await client.stop();
    try { fs.rmSync(projectDir, { recursive: true, force: true }); } catch (_) { /* best effort */ }
  }

  await checkMissingJava();
  await checkInFlightSuppression();

  for (const line of results) console.log(line);
  console.log(`\nPassed: ${passed}, Failed: ${failed}`);
  if (failed > 0) process.exit(1);
}

main();
