'use strict';

function writeMessage(stream, message) {
  const body = Buffer.from(JSON.stringify(message), 'utf8');
  stream.write(`Content-Length: ${body.length}\r\n\r\n`);
  stream.write(body);
}

class MessageReader {
  constructor(onMessage) {
    this.onMessage = onMessage;
    this.buffer = Buffer.alloc(0);
    this.maxBufferSize = 16 * 1024 * 1024;
  }

  push(chunk) {
    this.buffer = this.buffer.length === 0
      ? Buffer.from(chunk)
      : Buffer.concat([this.buffer, chunk]);

    while (true) {
      const headerEnd = this.buffer.indexOf('\r\n\r\n');
      if (headerEnd < 0) {
        if (this.buffer.length > this.maxBufferSize) {
          this.buffer = Buffer.alloc(0);
        }
        return;
      }

      const header = this.buffer.subarray(0, headerEnd).toString('ascii');
      const match = /(?:^|\r\n)Content-Length:\s*(\d+)/i.exec(header);
      if (!match) {
        this.buffer = this.buffer.subarray(headerEnd + 4);
        continue;
      }

      const length = Number(match[1]);
      const bodyStart = headerEnd + 4;
      if (!Number.isFinite(length) || bodyStart + length > this.maxBufferSize) {
        process.stderr.write(`luch-lsp-proxy: invalid or oversized Content-Length: ${match[1]}\n`);
        this.buffer = Buffer.alloc(0);
        return;
      }
      if (this.buffer.length < bodyStart + length) {
        return;
      }

      const body = this.buffer.subarray(bodyStart, bodyStart + length).toString('utf8');
      this.buffer = this.buffer.subarray(bodyStart + length);

      try {
        this.onMessage(JSON.parse(body));
      } catch (error) {
        process.stderr.write(`luch-lsp-proxy: invalid JSON-RPC message: ${error.message}\n`);
      }
    }
  }
}

module.exports = { MessageReader, writeMessage };
