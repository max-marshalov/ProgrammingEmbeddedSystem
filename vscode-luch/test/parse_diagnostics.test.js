'use strict';

const assert = require('node:assert');
const { normPath, parseDiagnostics } = require('../client/diagnostics');
let passed = 0;
function test(name, run) { run(); passed++; console.log(`[OK] ${name}`); }
const current = 'C:\\Work\\Project\\main.luch';
const tmp = 'C:\\Temp\\luch-check.luch';
const error = (file, line = 2, column = 3, code = 'SYNTAX_ERROR', message = 'bad input') => `[ERROR] ${file}:${line}:${column}: ${code}: ${message}`;
test('normPath', () => assert.equal(normPath('C:\\Work\\\\Project\\'), 'c:/work/project'));
test('normPath keeps case on posix paths', () => assert.equal(normPath('/home/User/Project/Foo.luch'), '/home/User/Project/Foo.luch'));
test('current file', () => assert.equal(parseDiagnostics(error(current), current, tmp).length, 1));
test('temporary file', () => assert.equal(parseDiagnostics(error(tmp), current, tmp).length, 1));
test('foreign file', () => assert.equal(parseDiagnostics(error('C:\\Other\\file.luch'), current, tmp).length, 0));
test('CRLF', () => assert.equal(parseDiagnostics(`${error(current)}\r\n`, current, tmp).length, 1));
test('non-error text', () => assert.equal(parseDiagnostics('ordinary compiler output', current, tmp).length, 0));
test('multiple diagnostics', () => { const result = parseDiagnostics(`${error(current)}\n${error(tmp, 4, 5, 'TYPE_ERROR')}`, current, tmp); assert.equal(result.length, 2); assert.equal(result[1].code, 'TYPE_ERROR'); });
test('severity is LSP Error (1)', () => assert.equal(parseDiagnostics(error(current), current, tmp)[0].severity, 1));
test('position is zero-based', () => { const d = parseDiagnostics(error(current, 2, 3), current, tmp)[0]; assert.deepEqual(d.range.start, { line: 1, character: 2 }); });
console.log(`Passed: ${passed}`);
