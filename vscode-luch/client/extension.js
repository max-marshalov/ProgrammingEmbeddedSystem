'use strict';

const vscode = require('vscode');
const {
  LanguageClient,
  ServerOptions,
  TransportKind
} = require('vscode-languageclient/node');
const path = require('path');
const fs = require('fs');
const { execFile } = require('child_process');

let client;
let output;

/**
 * Активация расширения VS Code
 */
function activate(context) {
  console.log('[Luch Extension] activating');
  output = vscode.window.createOutputChannel('Luch');
  context.subscriptions.push(output);
  execFile('java', ['-version'], { timeout: 5000 }, (error) => {
    if (error) {
      output.appendLine(`[startup] Java not found: ${error.message}`);
      vscode.window.showWarningMessage('Java не найден. Укажите путь к компилятору Luch.', 'Открыть настройки').then((choice) => {
        if (choice) vscode.commands.executeCommand('workbench.action.openSettings', 'luch.compilerJar');
      });
    } else {
      output.appendLine('[startup] Java is available');
    }
  });

  // Путь к серверному скрипту
  const serverModule = context.asAbsolutePath(
    path.join('client', 'server.js')
  );

  const serverOptions = {
    run: {
      module: serverModule,
      transport: TransportKind.ipc
    },
    debug: {
      module: serverModule,
      transport: TransportKind.ipc,
      options: {
        execArgv: ['--nolazy', '--inspect=6009']
      }
    }
  };

  const clientOptions = {
    documentSelector: [{ scheme: 'file', language: 'luch' }],
    synchronize: {
      configurationSection: 'luch'
    },
    outputChannel: output
  };

  client = new LanguageClient(
    'luch-language-server',
    'Luch Language Server',
    serverOptions,
    clientOptions
  );

  client.start().then(() => {
    console.log('[Luch Extension] language client started');
  }).catch((err) => {
    console.error('[Luch Extension] failed to start language client:', err);
    vscode.window.showErrorMessage(`Luch language server failed to start: ${err.message}`);
  });

  // --- Команды сборки ---

  context.subscriptions.push(
    vscode.commands.registerCommand('vscode-luch.buildIR', async () => {
      await runBuildCommand('ir');
    })
  );

  context.subscriptions.push(
    vscode.commands.registerCommand('vscode-luch.buildFirmware', async () => {
      await runBuildCommand('firmware');
    })
  );

  context.subscriptions.push(
    vscode.commands.registerCommand('vscode-luch.checkFile', async () => {
      const editor = vscode.window.activeTextEditor;
      if (!editor || editor.document.languageId !== 'luch') {
        vscode.window.showInformationMessage('Откройте файл .luch для проверки.');
        return;
      }
      await client.sendRequest('workspace/executeCommand', {
        command: 'vscode-luch.checkFile',
        arguments: [{ textDocument: { uri: editor.document.uri.toString() } }]
      });
    })
  );

  context.subscriptions.push(
    vscode.commands.registerCommand('vscode-luch.showLog', () => output.show(true))
  );

  context.subscriptions.push(client);
}

function deactivate() {
  if (client) {
    return client.stop();
  }
  return undefined;
}

/**
 * Запуск команды сборки через JAR компилятора
 */
async function runBuildCommand(mode) {
  const workspaceFolder = vscode.workspace.workspaceFolders && vscode.workspace.workspaceFolders[0];
  if (!workspaceFolder) {
    vscode.window.showErrorMessage('Нет открытой рабочей папки (workspace).');
    return;
  }

  const workspaceRoot = workspaceFolder.uri.fsPath;
  const config = vscode.workspace.getConfiguration('luch');

  const compilerJar = config.get('compilerJar') ||
    findCompilerJar(workspaceRoot);

  if (!compilerJar || !fs.existsSync(compilerJar)) {
    vscode.window.showErrorMessage(
      'JAR компилятора luch не найден. Укажите luch.compilerJar в настройках или соберите проект (./mvnw package в compiler/).'
    );
    return;
  }

  const editor = vscode.window.activeTextEditor;
  if (!editor || editor.document.languageId !== 'luch') {
    vscode.window.showInformationMessage('Откройте файл .luch для сборки.');
    return;
  }

  const sourceFile = editor.document.uri.fsPath;

  // Выбираем выходной файл
  const defaultOut = mode === 'ir'
    ? sourceFile.replace(/\.luch$/, '.ll')
    : sourceFile.replace(/\.luch$/, '.bin');

  const outputFile = await vscode.window.showSaveDialog({
    defaultUri: vscode.Uri.file(defaultOut),
    saveLabel: mode === 'ir' ? 'Сохранить LLVM IR как' : 'Сохранить прошивку как',
    filters: mode === 'ir'
      ? { 'LLVM IR': ['ll'] }
      : { 'Firmware binary': ['bin'] }
  });

  if (!outputFile) return;

  const outputPath = outputFile.fsPath;

  // Аргументы компилятора
  let args;
  if (mode === 'ir') {
    if (!outputPath.endsWith('.ll')) {
      vscode.window.showErrorMessage('LLVM IR output must have the .ll extension');
      return;
    }
    args = [sourceFile, '-o', outputPath];
  } else {
    if (!outputPath.endsWith('.bin')) {
      vscode.window.showErrorMessage('Firmware output must have the .bin extension');
      return;
    }
    const profile = config.get('profile', 'flash');
    const llvmBin = config.get('llvmBin', '');
    const runtimeDir = config.get('runtimeDir', '');

    args = [sourceFile, '--profile', profile];
    if (llvmBin) args.push('--llvm-bin', llvmBin);
    if (runtimeDir) args.push('--runtime', runtimeDir);
    args.push('-o', outputPath);
  }

  // Запуск в терминале VS Code (видно пользователю)
  const terminalName = `Luch Build (${path.basename(sourceFile)} → ${mode === 'ir' ? 'IR' : 'Firmware'})`;
  const terminal = vscode.window.createTerminal({
    name: terminalName,
    cwd: workspaceRoot
  });

  const shellQuote = (arg) => `'${String(arg).replace(/'/g, `'\\''`)}'`;
  const cmd = `java -jar ${shellQuote(compilerJar)} ${args.map(shellQuote).join(' ')}`;
  output.appendLine('[build] ' + cmd);
  terminal.sendText(cmd);
  terminal.show();

  vscode.window.showInformationMessage(
    `Luch: запущена сборка ${mode === 'ir' ? 'LLVM IR' : 'прошивки'}. См. терминал "${terminalName}".`
  );
}

/**
 * Поиск JAR компилятора в workspace
 */
function findCompilerJar(workspaceRoot) {
  const candidates = [
    path.join(workspaceRoot, 'compiler', 'target', 'compiler-0.1.0-SNAPSHOT.jar'),
    path.join(workspaceRoot, 'compiler', 'target', 'original-compiler-0.1.0-SNAPSHOT.jar'),
    path.join(workspaceRoot, '..', 'compiler', 'target', 'compiler-0.1.0-SNAPSHOT.jar'),
    path.join(workspaceRoot, '..', 'compiler', 'target', 'original-compiler-0.1.0-SNAPSHOT.jar')
  ];
  for (const c of candidates) {
    if (fs.existsSync(c)) return c;
  }
  return null;
}

module.exports = { activate, deactivate };
