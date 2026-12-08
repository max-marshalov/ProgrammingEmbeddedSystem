// Structural checks for the TextMate grammar without extra dependencies.
// The regex probes mirror the Oniguruma rules; they are not a tokenizer.
'use strict';

const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');

const grammar = JSON.parse(fs.readFileSync(path.join(__dirname, '..', 'syntaxes', 'luch.tmLanguage.json'), 'utf8'));
let passed = 0;
function test(name, run) { run(); passed++; console.log(`[OK] ${name}`); }

test('patterns include #strings', () => {
  const includes = grammar.patterns.map((p) => p.include);
  assert.ok(includes.includes('#strings'));
  assert.ok(includes.indexOf('#strings') < includes.indexOf('#keywords'));
});

test('types include str', () => {
  assert.ok(new RegExp(grammar.repository.types.patterns[0].match).test('str'));
});

const strings = grammar.repository.strings.patterns;
test('strings repo: unterminated rule before quoted string', () => {
  assert.equal(strings[0].name, 'invalid.illegal.unterminated-string.luch');
  assert.equal(strings[1].name, 'string.quoted.double.luch');
});

const unterminatedRe = new RegExp(strings[0].match, 'y');
test('unterminated string at end of line flagged', () => {
  unterminatedRe.lastIndex = 0;
  assert.ok(unterminatedRe.test('"abc;'));
  unterminatedRe.lastIndex = 0;
  assert.ok(!unterminatedRe.test('"ab"'));
});

const escapeRe = new RegExp(strings[1].patterns[0].match);
const badEscapeRe = new RegExp(strings[1].patterns[1].match);
test('valid escapes per language spec', () => {
  for (const escape of ['\\\\', '\\"', '\\n', '\\r', '\\t']) {
    assert.ok(escapeRe.test(escape), `expected valid escape: ${escape}`);
  }
});

test('unknown escape flagged as invalid', () => {
  assert.ok(badEscapeRe.test('\\q'));
  assert.ok(!escapeRe.test('\\q'));
});

test('literal rules: multi-digit base literals and float before dec', () => {
  const literals = grammar.repository.literals.patterns;
  assert.equal(literals[0].name, 'constant.numeric.float.luch');
  const byName = Object.fromEntries(literals.map((p) => [p.name, new RegExp(p.match)]));
  assert.ok(byName['constant.numeric.integer.hex.luch'].test('0xFF'));
  assert.ok(byName['constant.numeric.integer.bin.luch'].test('0b101'));
  assert.ok(byName['constant.numeric.integer.oct.luch'].test('0o777'));
  assert.ok(byName['constant.numeric.float.luch'].test('3.14'));
});

test('scope names stable', () => {
  assert.equal(grammar.repository.types.patterns[0].name, 'storage.type.luch');
  assert.equal(grammar.repository.strings.patterns[1].name, 'string.quoted.double.luch');
  assert.equal(grammar.repository.keywords.patterns[0].name, 'keyword.control.luch');
});

console.log(`Passed: ${passed}`);
