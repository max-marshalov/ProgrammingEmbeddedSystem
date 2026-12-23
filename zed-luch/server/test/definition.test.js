'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawn } = require('node:child_process');
const test = require('node:test');
const { pathToFileURL } = require('node:url');
const { MessageReader, writeMessage } = require('../jsonrpc');

const REPO_ROOT = path.resolve(__dirname, '..', '..', '..');
const PROXY = path.join(REPO_ROOT, 'zed-luch', 'server', 'proxy.js');
const FAKE_SERVER = path.join(__dirname, 'fake-server.js');

test('adds definitionProvider and resolves definitions across files', async t => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'luch-lsp-test-'));
  const mainPath = path.join(dir, 'main.luch');
  const sharedPath = path.join(dir, 'shared.luch');
  const mainUri = pathToFileURL(mainPath).href;
  const sharedUri = pathToFileURL(sharedPath).href;

  fs.writeFileSync(mainPath, 'fn main() -> void {\n    shared();\n}\n');
  fs.writeFileSync(sharedPath, 'fn shared() -> void {\n}\n');

  const proxy = spawn(process.execPath, [PROXY], {
    cwd: REPO_ROOT,
    env: { ...process.env, LUCH_LSP_SERVER: FAKE_SERVER },
    stdio: ['pipe', 'pipe', 'pipe'],
  });

  const messages = [];
  const reader = new MessageReader(message => messages.push(message));
  proxy.stdout.on('data', chunk => reader.push(chunk));
  proxy.stderr.on('data', chunk => process.stderr.write(chunk));

  t.after(() => {
    proxy.kill();
    fs.rmSync(dir, { recursive: true, force: true });
  });

  const waitFor = (predicate, timeout = 3000) => new Promise((resolve, reject) => {
    const started = Date.now();
    const check = () => {
      const index = messages.findIndex(predicate);
      if (index >= 0) {
        resolve(messages.splice(index, 1)[0]);
        return;
      }
      if (Date.now() - started > timeout) {
        reject(new Error('timed out waiting for JSON-RPC response'));
        return;
      }
      setTimeout(check, 10);
    };
    check();
  });

  writeMessage(proxy.stdin, {
    jsonrpc: '2.0',
    id: 1,
    method: 'initialize',
    params: {
      rootUri: pathToFileURL(dir).href,
      capabilities: {},
    },
  });

  const initialize = await waitFor(message => message.id === 1);
  assert.equal(initialize.result.capabilities.definitionProvider, true);
  assert.equal(initialize.result.capabilities.hoverProvider, true);
  assert.equal(initialize.result.serverInfo.name, 'fake-luch-lsp');

  writeMessage(proxy.stdin, {
    jsonrpc: '2.0',
    method: 'textDocument/didOpen',
    params: {
      textDocument: {
        uri: mainUri,
        languageId: 'luch',
        version: 1,
        text: fs.readFileSync(mainPath, 'utf8'),
      },
    },
  });

  writeMessage(proxy.stdin, {
    jsonrpc: '2.0',
    method: 'textDocument/didChange',
    params: {
      textDocument: { uri: mainUri, version: 2 },
      contentChanges: [
        {
          range: {
            start: { line: 0, character: 0 },
            end: { line: 0, character: 0 },
          },
          text: '// header comment\n',
        },
      ],
    },
  });

  writeMessage(proxy.stdin, {
    jsonrpc: '2.0',
    id: 2,
    method: 'textDocument/definition',
    params: {
      textDocument: { uri: mainUri },
      position: { line: 2, character: 5 },
    },
  });

  const definition = await waitFor(message => message.id === 2);
  assert.ok(Array.isArray(definition.result));
  assert.equal(definition.result[0].uri, sharedUri);
  assert.deepEqual(definition.result[0].range.start, { line: 0, character: 3 });
  assert.deepEqual(definition.result[0].range.end, { line: 0, character: 9 });
});


test('answers initialize and definitions when the LSP server is missing', async t => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'luch-lsp-fallback-'));
  const mainPath = path.join(dir, 'main.luch');
  const sharedPath = path.join(dir, 'shared.luch');
  const mainUri = pathToFileURL(mainPath).href;
  const sharedUri = pathToFileURL(sharedPath).href;

  fs.writeFileSync(mainPath, 'fn main() -> void {\n    shared();\n}\n');
  fs.writeFileSync(sharedPath, 'fn shared() -> void {\n}\n');

  const proxy = spawn(process.execPath, [PROXY], {
    cwd: REPO_ROOT,
    env: { ...process.env, LUCH_LSP_SERVER: path.join(__dirname, 'dead-server.js') },
    stdio: ['pipe', 'pipe', 'pipe'],
  });

  const messages = [];
  const reader = new MessageReader(message => messages.push(message));
  proxy.stdout.on('data', chunk => reader.push(chunk));
  proxy.stderr.on('data', chunk => process.stderr.write(chunk));

  t.after(() => {
    proxy.kill();
    fs.rmSync(dir, { recursive: true, force: true });
  });

  const waitFor = (predicate, timeout = 5000) => new Promise((resolve, reject) => {
    const started = Date.now();
    const check = () => {
      const index = messages.findIndex(predicate);
      if (index >= 0) {
        resolve(messages.splice(index, 1)[0]);
        return;
      }
      if (Date.now() - started > timeout) {
        reject(new Error('timed out waiting for JSON-RPC response'));
        return;
      }
      setTimeout(check, 10);
    };
    check();
  });

  writeMessage(proxy.stdin, {
    jsonrpc: '2.0',
    id: 1,
    method: 'initialize',
    params: { rootUri: pathToFileURL(dir).href, capabilities: {} },
  });

  const initialize = await waitFor(message => message.id === 1);
  assert.equal(initialize.result.capabilities.definitionProvider, true);
  assert.equal(initialize.result.serverInfo.name, 'luch-lsp-proxy');

  writeMessage(proxy.stdin, {
    jsonrpc: '2.0',
    method: 'textDocument/didOpen',
    params: {
      textDocument: {
        uri: mainUri,
        languageId: 'luch',
        version: 1,
        text: fs.readFileSync(mainPath, 'utf8'),
      },
    },
  });

  writeMessage(proxy.stdin, {
    jsonrpc: '2.0',
    id: 2,
    method: 'textDocument/definition',
    params: {
      textDocument: { uri: mainUri },
      position: { line: 1, character: 5 },
    },
  });

  const definition = await waitFor(message => message.id === 2);
  assert.equal(definition.result[0].uri, sharedUri);
  assert.deepEqual(definition.result[0].range.start, { line: 0, character: 3 });
});
