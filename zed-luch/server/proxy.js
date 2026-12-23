#!/usr/bin/env node
'use strict';

const fs = require('node:fs');
const path = require('node:path');
const { spawn } = require('node:child_process');
const { fileURLToPath, pathToFileURL } = require('node:url');
const { MessageReader, writeMessage } = require('./jsonrpc');

const REPO_ROOT = path.resolve(__dirname, '..', '..');
const DEFAULT_SERVER = path.join(REPO_ROOT, 'vscode-luch', 'client', 'server.js');
const SERVER_PATH = process.env.LUCH_LSP_SERVER || DEFAULT_SERVER;
const MAX_FILES = 2000;

const KEYWORDS = new Set([
  'as', 'atomic_u32', 'bool', 'break', 'const', 'continue', 'else', 'enum',
  'false', 'float', 'fn', 'for', 'i8', 'i16', 'i32', 'if', 'import', 'let',
  'mref', 'pub', 'ref', 'return', 'static', 'str', 'struct', 'switch', 'true',
  'u8', 'u16', 'u32', 'void', 'while',
]);

const documents = new Map();
let rootPath = process.cwd();
let initializeId = null;
let initializeAnswered = false;
let initializeTimer = null;
let child = null;
let shuttingDown = false;

const serverReader = new MessageReader(handleServerMessage);
const clientReader = new MessageReader(handleClientMessage);

function startServer() {
  try {
    child = spawn(process.execPath, [SERVER_PATH, '--stdio'], {
      cwd: rootPath,
      env: process.env,
      stdio: ['pipe', 'pipe', 'pipe'],
    });
  } catch (error) {
    process.stderr.write(`luch-lsp-proxy: could not start ${SERVER_PATH}: ${error.message}\n`);
    child = null;
    return;
  }

  child.stdout.on('data', chunk => serverReader.push(chunk));
  child.stderr.on('data', chunk => process.stderr.write(chunk));
  child.on('error', error => {
    process.stderr.write(`luch-lsp-proxy: LSP server error: ${error.message}\n`);
    child = null;
  });
  child.on('exit', (code, signal) => {
    if (!shuttingDown) {
      process.stderr.write(`luch-lsp-proxy: LSP server exited (${signal || code}); local Go to Definition remains available\n`);
    }
    child = null;
  });
}

function sendToClient(message) {
  writeMessage(process.stdout, message);
}

function sendToServer(message) {
  if (!child || !child.stdin.writable) {
    return false;
  }
  try {
    writeMessage(child.stdin, message);
    return true;
  } catch (error) {
    process.stderr.write(`luch-lsp-proxy: could not write to LSP server: ${error.message}\n`);
    return false;
  }
}

function fallbackResult(message) {
  switch (message.method) {
    case 'textDocument/completion':
      return [];
    case 'textDocument/hover':
    case 'textDocument/documentSymbol':
    case 'textDocument/foldingRange':
      return null;
    case 'workspace/configuration':
    case 'shutdown':
      return null;
    default:
      return undefined;
  }
}

function handleClientMessage(message) {
  if (message.method === 'initialize' && message.id !== undefined) {
    initializeId = message.id;
    initializeAnswered = false;
    updateRoot(message.params || {});

    if (!initializeTimer) {
      initializeTimer = setTimeout(() => {
        if (!initializeAnswered) {
          answerInitialize();
        }
      }, 2000);
    }
  }

  if (message.method === 'textDocument/definition') {
    const result = findDefinition(message.params || {});
    sendToClient({
      jsonrpc: '2.0',
      id: message.id,
      result: result ? [result] : null,
    });
    return;
  }

  if (message.method === 'textDocument/didOpen') {
    const document = message.params && message.params.textDocument;
    if (document && typeof document.uri === 'string' && typeof document.text === 'string') {
      documents.set(document.uri, document.text);
    }
    sendToServer(message);
    return;
  }

  if (message.method === 'textDocument/didChange') {
    const params = message.params || {};
    const document = params.textDocument;
    const changes = params.contentChanges || [];
    if (document && typeof document.uri === 'string' && Array.isArray(changes)) {
      const currentText = documentText(document.uri);
      if (currentText !== null) {
        documents.set(document.uri, applyContentChanges(currentText, changes));
      }
    }
    sendToServer(message);
    return;
  }

  if (message.method === 'textDocument/didClose') {
    const document = message.params && message.params.textDocument;
    if (document && typeof document.uri === 'string') {
      documents.delete(document.uri);
    }
    sendToServer(message);
    return;
  }

  if (message.method === 'exit') {
    shuttingDown = true;
    sendToServer(message);
    setTimeout(() => {
      if (child) {
        child.kill();
      }
      process.exit(0);
    }, 100);
    return;
  }

  if (!sendToServer(message) && message.id !== undefined) {
    const result = fallbackResult(message);
    if (result !== undefined) {
      sendToClient({ jsonrpc: '2.0', id: message.id, result });
      return;
    }
  }
}

function handleServerMessage(message) {
  if (initializeId !== null && message.id === initializeId) {
    if (initializeAnswered) {
      return;
    }
    initializeAnswered = true;
    clearInitializeTimer();

    const result = message.result && typeof message.result === 'object'
      ? message.result
      : {};
    const capabilities = result.capabilities && typeof result.capabilities === 'object'
      ? result.capabilities
      : {};
    capabilities.definitionProvider = true;
    if (!capabilities.textDocumentSync) {
      capabilities.textDocumentSync = 1;
    }
    result.capabilities = capabilities;
    message.result = result;
    sendToClient(message);
    return;
  }

  sendToClient(message);
}

function answerInitialize() {
  if (initializeAnswered || initializeId === null) {
    return;
  }
  initializeAnswered = true;
  clearInitializeTimer();
  sendToClient({
    jsonrpc: '2.0',
    id: initializeId,
    result: {
      capabilities: {
        textDocumentSync: 1,
        completionProvider: {
          triggerCharacters: ['@', '.', ':', '<'],
        },
        hoverProvider: true,
        documentSymbolProvider: true,
        foldingRangeProvider: true,
        definitionProvider: true,
      },
      serverInfo: {
        name: 'luch-lsp-proxy',
        version: '0.1.0',
      },
    },
  });
}

function clearInitializeTimer() {
  if (initializeTimer) {
    clearTimeout(initializeTimer);
    initializeTimer = null;
  }
}

function updateRoot(params) {
  if (Array.isArray(params.workspaceFolders) && params.workspaceFolders.length > 0) {
    const uri = params.workspaceFolders[0].uri;
    if (typeof uri === 'string') {
      try {
        rootPath = fileURLToPath(uri);
        return;
      } catch {
        // Fall through to rootUri/rootPath.
      }
    }
  }

  if (typeof params.rootUri === 'string') {
    try {
      rootPath = fileURLToPath(params.rootUri);
      return;
    } catch {
      // Fall through to rootPath.
    }
  }

  if (typeof params.rootPath === 'string' && params.rootPath.length > 0) {
    rootPath = params.rootPath;
  }
}

function findDefinition(params) {
  const textDocument = params.textDocument;
  const position = params.position;
  if (!textDocument || typeof textDocument.uri !== 'string' || !position) {
    return null;
  }

  const uri = textDocument.uri;
  const text = documentText(uri);
  if (text === null) {
    return null;
  }

  const word = wordAt(text, position.line, position.character);
  if (!word || KEYWORDS.has(word) || word.startsWith('@')) {
    return null;
  }

  const current = findInText(text, uri, word);
  if (current) {
    return current;
  }

  for (const [openUri, openText] of documents) {
    if (openUri === uri) {
      continue;
    }
    const location = findInText(openText, openUri, word);
    if (location) {
      return location;
    }
  }

  for (const filePath of workspaceFiles()) {
    const fileUri = pathToFileURL(filePath).href;
    if (fileUri === uri) {
      continue;
    }
    let fileText;
    try {
      fileText = fs.readFileSync(filePath, 'utf8');
    } catch {
      continue;
    }
    const location = findInText(fileText, fileUri, word);
    if (location) {
      return location;
    }
  }

  return null;
}

function positionToOffset(text, position) {
  let line = 0;
  let offset = 0;
  while (line < position.line && offset < text.length) {
    const nextNewline = text.indexOf('\n', offset);
    if (nextNewline < 0) {
      return text.length;
    }
    offset = nextNewline + 1;
    line += 1;
  }
  const lineEnd = text.indexOf('\n', offset);
  const maxOffset = lineEnd < 0 ? text.length : lineEnd;
  return Math.min(offset + Math.max(position.character, 0), maxOffset);
}

function applyContentChanges(text, changes) {
  let updated = text;
  for (const change of changes) {
    if (!change || typeof change.text !== 'string') {
      continue;
    }
    if (!change.range) {
      updated = change.text;
      continue;
    }
    const start = positionToOffset(updated, change.range.start);
    const end = positionToOffset(updated, change.range.end);
    updated = updated.slice(0, start) + change.text + updated.slice(end);
  }
  return updated;
}

function documentText(uri) {
  if (documents.has(uri)) {
    return documents.get(uri);
  }
  try {
    return fs.readFileSync(fileURLToPath(uri), 'utf8');
  } catch {
    return null;
  }
}

function wordAt(text, line, character) {
  const lines = text.split(/\r?\n/);
  const lineText = lines[line];
  if (lineText === undefined) {
    return null;
  }

  let start = Math.min(Math.max(character, 0), lineText.length);
  let end = start;
  const isWordChar = value => /[A-Za-z0-9_@]/.test(value);

  while (start > 0 && isWordChar(lineText[start - 1])) {
    start -= 1;
  }
  while (end < lineText.length && isWordChar(lineText[end])) {
    end += 1;
  }

  const word = lineText.slice(start, end);
  if (/^@[A-Za-z_][A-Za-z0-9_]*$/.test(word)) {
    return word;
  }
  return /^[A-Za-z_][A-Za-z0-9_]*$/.test(word) ? word : null;
}

function findInText(text, uri, word) {
  const masked = maskNonCode(text);
  const escaped = escapeRegExp(word);
  const patterns = [
    new RegExp(`\\bfn\\s+(${escaped})\\b`, 'g'),
    new RegExp(`\\bstruct\\s+(${escaped})\\b`, 'g'),
    new RegExp(`\\benum\\s+(${escaped})\\b`, 'g'),
    new RegExp(`\\b(?:const|static)\\s+(${escaped})\\b`, 'g'),
    new RegExp(`\\blet\\s+(${escaped})\\b`, 'g'),
    new RegExp(`(${escaped})\\s*:`, 'g'),
    new RegExp(`(${escaped})\\s*(?==|,|})`, 'g'),
  ];

  for (const pattern of patterns) {
    const match = pattern.exec(masked);
    if (match) {
      return locationAt(text, match.index + match[0].indexOf(match[1]), word.length, uri);
    }
  }

  return null;
}

function maskNonCode(text) {
  const replaceKeepingLines = match => match.replace(/[^\n]/g, ' ');
  return text.replace(
    /\/\/[^\n]*|\/\*[\s\S]*?\*\/|"(?:\\.|[^"\\])*"/g,
    replaceKeepingLines,
  );
}

function locationAt(text, index, length, uri) {
  const before = text.slice(0, index);
  const line = (before.match(/\n/g) || []).length;
  const lineStart = before.lastIndexOf('\n') + 1;
  const character = index - lineStart;
  return {
    uri,
    range: {
      start: { line, character },
      end: { line, character: character + length },
    },
  };
}

function workspaceFiles() {
  const files = [];
  const visit = dir => {
    if (files.length >= MAX_FILES) {
      return;
    }

    let entries;
    try {
      entries = fs.readdirSync(dir, { withFileTypes: true });
    } catch {
      return;
    }

    for (const entry of entries) {
      if (files.length >= MAX_FILES) {
        return;
      }
      if (entry.name === 'node_modules' || entry.name === 'target' || entry.name === '.git') {
        continue;
      }

      const fullPath = path.join(dir, entry.name);
      if (entry.isDirectory()) {
        if (!entry.name.startsWith('.')) {
          visit(fullPath);
        }
      } else if (entry.isFile() && entry.name.endsWith('.luch')) {
        files.push(fullPath);
      }
    }
  };

  visit(rootPath);
  files.sort();
  return files;
}

function escapeRegExp(value) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function shutdown(code) {
  shuttingDown = true;
  clearInitializeTimer();
  if (child) {
    child.kill();
  }
  process.exit(code);
}

process.stdin.on('data', chunk => clientReader.push(chunk));
process.stdin.on('end', () => shutdown(0));
process.on('SIGTERM', () => shutdown(0));
process.on('SIGINT', () => shutdown(0));

startServer();
