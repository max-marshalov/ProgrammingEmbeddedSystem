// Test script for vscode-luch plugin (cross-platform Node.js)
// Verifies integration with luch compiler via JAR

const { spawnSync } = require('child_process');
const { readFileSync, writeFileSync, existsSync, unlinkSync, mkdtempSync, rmSync, copyFileSync } = require('fs');
const { join } = require('path');
const { tmpdir } = require('os');

const scriptDir = __dirname;
const jarCandidate = join(scriptDir, '..', '..', 'compiler', 'target', 'compiler-0.1.0-SNAPSHOT.jar');

if (!existsSync(jarCandidate)) {
  console.log('SKIP: Compiler JAR not found. Build first: cd compiler && ./mvnw package');
  process.exit(0);
}

// Fixtures are copied to a temp dir so read-only checkouts and parallel
// runs never touch the repository tree.
const fixtureDir = mkdtempSync(join(tmpdir(), 'luch-fixtures-'));
for (const fixture of ['valid_main.luch', 'invalid_main.luch']) {
  copyFileSync(join(scriptDir, fixture), join(fixtureDir, fixture));
}

const jarPath = jarCandidate;
let passed = 0;
let failed = 0;

function runCompileTest({ name, sourceFile, outputFile, expectFailure = false, expectedErrorCodes = [] }) {
  console.log(`\n=== Test: ${name} ===`);

  const sourcePath = join(fixtureDir, sourceFile);

  // Normalize to UTF-8 without BOM
  const text = readFileSync(sourcePath, 'utf8').replace(/^\uFEFF/, '');
  writeFileSync(sourcePath, text, 'utf8');

  // Remove previous output artifact to avoid false positives
  if (existsSync(outputFile)) unlinkSync(outputFile);

  const proc = spawnSync('java', ['-jar', jarPath, sourcePath, '-o', outputFile], {
    encoding: 'utf8'
  });

  if (proc.error) {
    console.log(`  [FAIL] Failed to start java: ${proc.error.message}`);
    failed++;
    return;
  }

  const exitCode = proc.status !== null ? proc.status : -1;
  const stderr = proc.stderr || '';

  if (expectFailure) {
    if (exitCode === 0) {
      console.log('  [FAIL] Expected compilation error, but exit = 0');
      failed++;
      return;
    }
    console.log(`  [OK] Compilation error (exit ${exitCode})`);

    if (expectedErrorCodes.length) {
      let allFound = true;
      for (const code of expectedErrorCodes) {
        if (!stderr.includes(code)) {
          console.log(`  [FAIL] Code '${code}' not found in stderr`);
          allFound = false;
        }
      }
      if (allFound) {
        console.log(`  [OK] All error codes found: ${expectedErrorCodes.join(', ')}`);
        passed++;
      } else {
        failed++;
      }
    } else {
      passed++;
    }
  } else {
    if (exitCode !== 0) {
      console.log(`  [FAIL] Expected success, but exit = ${exitCode}`);
      console.log(`  stderr: ${stderr}`);
      failed++;
      return;
    }
    if (!existsSync(outputFile)) {
      console.log(`  [FAIL] Output file not created: ${outputFile}`);
      failed++;
      return;
    }
    console.log(`  [OK] Successful compilation -> ${outputFile}`);
    passed++;
  }
}

runCompileTest({
  name: 'Valid main.luch -> LLVM IR',
  sourceFile: 'valid_main.luch',
  outputFile: join(tmpdir(), 'valid_main.ll')
});

runCompileTest({
  name: 'Invalid syntax: missing ;',
  sourceFile: 'invalid_main.luch',
  outputFile: join(tmpdir(), 'invalid_main.ll'),
  expectFailure: true,
  expectedErrorCodes: ['SYNTAX_ERROR']
});

console.log('\n==============================');
console.log(`Passed: ${passed}, Failed: ${failed}`);
try { rmSync(fixtureDir, { recursive: true, force: true }); } catch (_) { /* best effort */ }
if (failed > 0) process.exit(1);
