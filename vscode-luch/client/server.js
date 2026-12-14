'use strict';

const { createConnection, ProposedFeatures, TextDocuments } = require('vscode-languageserver/node');
const { TextDocument } = require('vscode-languageserver-textdocument');
const { spawn } = require('child_process');
const { fileURLToPath } = require('url');
const path = require('path');
const fs = require('fs');
const os = require('os');
const crypto = require('crypto');
const { parseDiagnostics } = require('./diagnostics');

const connection = createConnection(ProposedFeatures.all);
const documents = new TextDocuments(TextDocument);
let config = { compilerJar: '', llvmBin: '', runtimeDir: '', profile: 'flash', diagnosticEnabled: true };
let configReady = Promise.resolve();
let warnedNoJar = false;
let reportedJavaFailure = false;
const activeByUri = new Map();
const validationSeq = new Map();
const validateTimers = new Map();

function uriToFsPath(uri) { try { return fileURLToPath(uri); } catch (_) { return uri.replace(/^file:\/\//, ''); } }
function uniqueTmpName(dir, suffix) { return path.join(dir, `.luch-check-${process.pid}-${crypto.randomBytes(4).toString('hex')}${suffix}`); }

connection.onInitialize(() => ({ capabilities: {
  textDocumentSync: { openClose: true, change: 1 },
  completionProvider: { triggerCharacters: ['@', '.', ':', '<'], resolveProvider: false },
  hoverProvider: true, documentSymbolProvider: true, foldingRangeProvider: true
} }));

function applyConfiguration(luch) {
  config = { compilerJar: luch.compilerJar || '', llvmBin: luch.llvmBin || '', runtimeDir: luch.runtimeDir || '', profile: luch.profile || 'flash', diagnosticEnabled: luch.diagnosticEnabled !== false };
}

connection.onInitialized(() => {
  configReady = connection.sendRequest('workspace/configuration', { items: [{ scopeUri: null, section: 'luch' }] })
    .then((settings) => {
      const luch = Array.isArray(settings) ? settings[0] : (settings && settings.luch);
      applyConfiguration(luch || {});
    }, () => {});
});

function clearDocumentDiagnostics(uri) {
  clearTimeout(validateTimers.get(uri));
  validateTimers.delete(uri);
  validationSeq.set(uri, (validationSeq.get(uri) || 0) + 1);
  const proc = activeByUri.get(uri);
  if (proc) {
    activeByUri.delete(uri);
    proc.kill();
  }
  connection.sendDiagnostics({ uri, diagnostics: [] });
}

connection.onDidChangeConfiguration((change) => {
  const wasEnabled = config.diagnosticEnabled;
  applyConfiguration((change.settings && change.settings.luch) || {});
  if (!config.diagnosticEnabled) {
    for (const document of documents.all()) {
      if (document.languageId === 'luch') clearDocumentDiagnostics(document.uri);
    }
  } else if (!wasEnabled) {
    for (const document of documents.all()) {
      if (document.languageId === 'luch') validateDocument(document);
    }
  }
});

function findCompilerJar(workspaceFolders) {
  if (config.compilerJar && fs.existsSync(config.compilerJar)) return config.compilerJar;
  const candidates = [];
  for (const folder of workspaceFolders || []) {
    const base = uriToFsPath(folder.uri);
    candidates.push(path.join(base, 'compiler', 'target', 'compiler-0.1.0-SNAPSHOT.jar'), path.join(base, 'compiler', 'target', 'original-compiler-0.1.0-SNAPSHOT.jar'));
    candidates.push(path.join(base, '..', 'compiler', 'target', 'compiler-0.1.0-SNAPSHOT.jar'), path.join(base, '..', 'compiler', 'target', 'original-compiler-0.1.0-SNAPSHOT.jar'));
  }
  candidates.push(path.join(process.cwd(), 'compiler', 'target', 'compiler-0.1.0-SNAPSHOT.jar'), path.join(__dirname, '..', '..', 'compiler', 'target', 'compiler-0.1.0-SNAPSHOT.jar'));
  return candidates.find((candidate) => fs.existsSync(candidate)) || null;
}

function runLuchCheck(sourcePath, sourceBytes, workspaceFolders, uri) {
  return new Promise((resolve) => {
    try {
      const jar = findCompilerJar(workspaceFolders);
      if (!jar) {
        if (!warnedNoJar) { warnedNoJar = true; connection.window.showWarningMessage('JAR компилятора Luch не найден. Укажите luch.compilerJar в настройках.'); }
        resolve([]); return;
      }
      let tmpFile = uniqueTmpName(path.dirname(sourcePath), '.luch');
      let tmpOutput = uniqueTmpName(path.dirname(sourcePath), '.ll');
      try {
        fs.writeFileSync(tmpFile, sourceBytes);
      } catch (_) {
        tmpFile = uniqueTmpName(os.tmpdir(), '.luch');
        tmpOutput = uniqueTmpName(os.tmpdir(), '.ll');
        fs.writeFileSync(tmpFile, sourceBytes);
      }
      const proc = spawn('java', ['-jar', jar, tmpFile, '-o', tmpOutput], { windowsHide: true });
      activeByUri.set(uri, proc);
      const timeout = setTimeout(() => proc.kill(), 30000);
      let stderr = '';
      let finished = false;
      proc.stdout.on('data', () => {});
      proc.stderr.on('data', (data) => { if (stderr.length < 1000000) stderr += data.toString(); });
      const finish = (spawnError) => {
        if (finished) return;
        finished = true;
        clearTimeout(timeout);
        try { fs.unlinkSync(tmpFile); } catch (_) {}
        try { fs.unlinkSync(tmpOutput); } catch (_) {}
        if (activeByUri.get(uri) === proc) activeByUri.delete(uri);
        if (spawnError) {
          const message = `Не удалось запустить java для компилятора Luch: ${spawnError.message}`;
          if (!reportedJavaFailure) {
            reportedJavaFailure = true;
            connection.console.error(message);
            Promise.resolve(connection.window.showErrorMessage(message)).catch(() => {});
          }
          resolve([]);
          return;
        }
        resolve(parseDiagnostics(stderr, sourcePath, tmpFile));
      };
      proc.on('close', () => finish(null));
      proc.on('error', (error) => finish(error));
    } catch (_) {
      resolve([]);
    }
  });
}

async function validateDocument(document) {
  await configReady;
  if (!config.diagnosticEnabled) { connection.sendDiagnostics({ uri: document.uri, diagnostics: [] }); return; }
  const previous = activeByUri.get(document.uri);
  if (previous) previous.kill();
  const seq = (validationSeq.get(document.uri) || 0) + 1;
  validationSeq.set(document.uri, seq);
  let workspaceFolders;
  try { workspaceFolders = (connection.workspace ? await connection.workspace.getWorkspaceFolders() : null) || []; } catch (_) { workspaceFolders = []; }
  try {
    const diagnostics = await runLuchCheck(uriToFsPath(document.uri), Buffer.from(document.getText(), 'utf8'), workspaceFolders, document.uri);
    if (validationSeq.get(document.uri) !== seq) return;
    if (!documents.get(document.uri)) return;
    if (!config.diagnosticEnabled) return;
    connection.sendDiagnostics({ uri: document.uri, diagnostics });
  } catch (error) {
    connection.console.error(`luch check failed for ${document.uri}: ${error.message}`);
  }
}

const builtins = ['@read_volatile_u8', '@write_volatile_u8', '@dmb', '@len', '@critical'];
const keywords = ['fn', 'let', 'static', 'const', 'import', 'pub', 'enum', 'struct', 'if', 'else', 'while', 'for', 'return', 'break', 'continue', 'as', 'switch'];
const types = ['i8', 'i16', 'i32', 'u8', 'u16', 'u32', 'bool', 'float', 'void', 'str', 'ref', 'mref', 'atomic_u32'];
const hoverText = {
  i8: 'Signed 8-bit integer.', i16: 'Signed 16-bit integer.', i32: 'Signed 32-bit integer.', u8: 'Unsigned 8-bit integer.', u16: 'Unsigned 16-bit integer.', u32: 'Unsigned 32-bit integer.', bool: 'Boolean value.', float: 'Single-precision floating point value.', void: 'No value.', str: 'Immutable string (pointer + length descriptor).', ref: 'Immutable reference.', mref: 'Mutable reference.', atomic_u32: 'Atomic unsigned 32-bit value.',
  '@read_volatile_u8': 'Reads an 8-bit volatile memory location.', '@write_volatile_u8': 'Writes an 8-bit volatile memory location.', '@dmb': 'Emits a data memory barrier.', '@len': 'Returns the length of a string, array, or slice.', '@critical': 'Runs a block with interrupts disabled.', fn: 'Declares a function.', switch: 'Selects a branch by matching a value.'
};

connection.onCompletion((params) => {
  const document = documents.get(params.textDocument.uri);
  const prefix = document ? document.getText({ start: { line: params.position.line, character: Math.max(0, params.position.character - 1) }, end: params.position }) : '';
  if (prefix === '@') return [...builtins.map((label) => ({ label, kind: 3 })), { label: '@[isr(...)]', kind: 15, insertText: '[isr(${1:IRQn})]', insertTextFormat: 2 }];
  return [...keywords, ...types, ...builtins].map((label) => ({ label, kind: builtins.includes(label) ? 3 : 14 }));
});
connection.onHover((params) => {
  const document = documents.get(params.textDocument.uri);
  if (!document) return null;
  const line = document.getText().split(/\r?\n/)[params.position.line] || '';
  const words = [...line.matchAll(/@?[A-Za-z_]\w*/g)];
  const found = words.find((match) => params.position.character >= match.index && params.position.character <= match.index + match[0].length);
  return found && hoverText[found[0]] ? { contents: { kind: 'markdown', value: `**${found[0]}** — ${hoverText[found[0]]}` } } : null;
});
connection.onDocumentSymbol((params) => {
  const document = documents.get(params.textDocument.uri);
  if (!document) return [];
  const kinds = { fn: 12, struct: 23, enum: 10, static: 13, const: 14 };
  return document.getText().split(/\r?\n/).flatMap((line, index) => {
    const match = line.match(/^\s*(?:pub\s+)?(fn|struct|enum|static|const)\s+([A-Za-z_]\w*)/);
    if (!match) return [];
    const start = line.indexOf(match[2]);
    return [{ name: match[2], kind: kinds[match[1]], range: { start: { line: index, character: 0 }, end: { line: index, character: line.length } }, selectionRange: { start: { line: index, character: start }, end: { line: index, character: start + match[2].length } } }];
  });
});
connection.onFoldingRanges((params) => {
  const document = documents.get(params.textDocument.uri);
  if (!document) return [];
  const ranges = []; const stack = []; let inBlockComment = false;
  for (const [lineNumber, original] of document.getText().split(/\r?\n/).entries()) {
    let line = original.replace(/"(?:\\.|[^"\\])*"/g, '');
    if (inBlockComment) { const end = line.indexOf('*/'); if (end < 0) continue; line = line.slice(end + 2); inBlockComment = false; }
    const begin = line.indexOf('/*'); if (begin >= 0) { const end = line.indexOf('*/', begin + 2); if (end < 0) { line = line.slice(0, begin); inBlockComment = true; } else line = line.slice(0, begin) + line.slice(end + 2); }
    line = line.split('//', 1)[0];
    for (const char of line) { if (char === '{') stack.push(lineNumber); if (char === '}' && stack.length) { const startLine = stack.pop(); if (lineNumber > startLine) ranges.push({ startLine, endLine: lineNumber, kind: 'region' }); } }
  }
  return ranges;
});

documents.onDidOpen((event) => { if (event.document.languageId === 'luch') validateDocument(event.document); });
documents.onDidChangeContent((event) => { if (event.document.languageId !== 'luch' || event.document.version === 1) return; clearTimeout(validateTimers.get(event.document.uri)); validateTimers.set(event.document.uri, setTimeout(() => validateDocument(event.document), 800)); });
documents.onDidSave((event) => { if (event.document.languageId === 'luch') { clearTimeout(validateTimers.get(event.document.uri)); validateDocument(event.document); } });
documents.onDidClose((event) => { clearTimeout(validateTimers.get(event.document.uri)); validateTimers.delete(event.document.uri); validationSeq.delete(event.document.uri); const proc = activeByUri.get(event.document.uri); if (proc) proc.kill(); connection.sendDiagnostics({ uri: event.document.uri, diagnostics: [] }); });
connection.onExecuteCommand(async (params) => { if (params.command !== 'vscode-luch.checkFile') return; const uri = params.arguments?.[0]?.textDocument?.uri; const document = uri ? documents.get(uri) : undefined; if (document && document.languageId === 'luch') await validateDocument(document); });
documents.listen(connection);
connection.listen();
