'use strict';

const { MessageReader, writeMessage } = require('../jsonrpc');

const reader = new MessageReader(message => {
  if (message.method === 'initialize') {
    writeMessage(process.stdout, {
      jsonrpc: '2.0',
      id: message.id,
      result: {
        capabilities: {
          textDocumentSync: 1,
          hoverProvider: true,
        },
        serverInfo: { name: 'fake-luch-lsp', version: '0.0.0' },
      },
    });
  } else if (message.method === 'shutdown') {
    writeMessage(process.stdout, { jsonrpc: '2.0', id: message.id, result: null });
  } else if (message.method === 'exit') {
    process.exit(0);
  }
});

process.stdin.on('data', chunk => reader.push(chunk));
process.stdin.on('end', () => process.exit(0));
