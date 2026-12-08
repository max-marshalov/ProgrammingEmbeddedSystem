'use strict';

function normPath(p) {
  const normalized = p.replace(/\\/g, '/').replace(/\/{2,}/g, '/').replace(/\/$/, '');
  return /^[a-zA-Z]:\//.test(normalized) ? normalized.toLowerCase() : normalized;
}

function parseDiagnostics(stderr, currentFile, tmpPath) {
  const diagnostics = [];
  const errorRe = /^\[ERROR\]\s+(.+?):(\d+):(\d+):\s+([A-Z_]+):\s*(.*)$/;
  const target = normPath(currentFile);
  const tmp = normPath(tmpPath);
  for (const line of stderr.split(/\r?\n/)) {
    const match = line.match(errorRe);
    if (!match) continue;
    const [, file, lineStr, colStr, code, message] = match;
    const normalizedFile = normPath(file);
    if (normalizedFile !== target && normalizedFile !== tmp) continue;
    const start = { line: Math.max(0, Number.parseInt(lineStr, 10) - 1), character: Math.max(0, Number.parseInt(colStr, 10) - 1) };
    diagnostics.push({ range: { start, end: { line: start.line, character: start.character + 1 } }, severity: 1, code, source: 'luch', message: `${code}: ${message}` });
  }
  return diagnostics;
}

module.exports = { normPath, parseDiagnostics };
