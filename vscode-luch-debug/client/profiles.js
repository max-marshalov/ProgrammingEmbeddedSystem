'use strict';
const v = require('vscode');
const { validate, preflight } = require('./preflight');
const {page} = require('./webview');
const jsonc = require('./jsonc');
const templates = require('../package.json').contributes.debuggers[0].initialConfigurations;
const empty = '{\n    "version": "0.2.0",\n    "configurations": []\n}\n';
const uriFor = folder => v.Uri.joinPath(folder.uri, '.vscode', 'launch.json');

function toolDefaults(cfg, folder) {
    const prefs=v.workspace.getConfiguration('luch.debug',folder?.uri);
    const result={...cfg,server:{...cfg.server}};
    if(!result.gdbPath && prefs.get('gdbPath')) result.gdbPath=prefs.get('gdbPath');
    const executable=prefs.get(result.server.kind==='openocd'?'openocdPath':'qemuPath');
    if(!result.server.executable && executable) result.server.executable=executable;
    if(!result.server.llvmBin && prefs.get('llvmBin')) result.server.llvmBin=prefs.get('llvmBin');
    const devices=prefs.get('svdFiles',{});
    if(!result.svdPath && Object.hasOwn(devices,cfg.device)) result.svdPath=devices[cfg.device];
    return result;
}

function trusted() {
    if (!v.workspace.isTrusted) throw new Error('A trusted workspace is required.');
}
function startProfile(item) {
    if(item.config?.type!=='luch') throw new Error('Choose a Luch debug profile.');
    return v.debug.startDebugging(item.folder,item.config);
}
async function pickFolder() {
    const folders = v.workspace.workspaceFolders || [];
    if (!folders.length) throw new Error('Open a project folder first.');
    return folders.length === 1 ? folders[0] : v.window.showWorkspaceFolderPick();
}
async function document(folder, create = false) {
    const uri = uriFor(folder);
    try { await v.workspace.fs.stat(uri); }
    catch (err) {
        if (err.code !== 'FileNotFound') throw err;
        if (!create) return;
        await v.workspace.fs.createDirectory(v.Uri.joinPath(folder.uri, '.vscode'));
        const edit = new v.WorkspaceEdit();
        edit.createFile(uri, { ignoreIfExists: false });
        edit.insert(uri, new v.Position(0,0),empty);
        if (!await v.workspace.applyEdit(edit)) throw new Error('Cannot create launch.json.');
    }
    return v.workspace.openTextDocument(uri);
}
const saves = new Map();
async function save(item, updated) {
    const key = uriFor(item.folder).toString();
    const previous = saves.get(key) || Promise.resolve();
    const pending = previous.catch(()=>{}).then(()=>saveDocument(item, updated));
    saves.set(key, pending);
    try { return await pending; }
    finally { if (saves.get(key) === pending) saves.delete(key); }
}
async function saveDocument(item, updated) {
    trusted();
    const doc = await document(item.folder, true);
    const old = doc.getText();
    const next = jsonc.change(old, item.index, item.config, updated);
    if (old !== next) {
        // Keep all unaffected document ranges and concurrent editor state intact.
        let from = 0, end = 0;
        while (old[from] === next[from] && from < old.length && from < next.length) from++;
        while (end < Math.min(old.length, next.length) - from && old[old.length-1-end] === next[next.length-1-end]) end++;
        const edit = new v.WorkspaceEdit();
        edit.replace(doc.uri, new v.Range(doc.positionAt(from), doc.positionAt(old.length-end)), next.slice(from,next.length-end));
        if (!await v.workspace.applyEdit(edit) || !await doc.save()) throw new Error('Could not save launch.json.');
    }
    return updated && { folder: item.folder, index: jsonc.read(next).findIndex(p => p.name === updated.name), config: updated };
}

function profiles(context, command) {
    const changed = new v.EventEmitter();
    const list = async () => {
        const result = [];
        for (const folder of v.workspace.workspaceFolders || []) {
            try {
                const doc = await document(folder);
                if (doc) jsonc.read(doc.getText()).forEach((config, index) => {
                    if (config.type === 'luch') result.push({ folder, index, config });
                });
            } catch (e) { console.warn(`${folder.name}/.vscode/launch.json: ${e.message}`); }
        }
        return result;
    };
    const defaults = folder => context.workspaceState.get('default:' + folder.uri.toString());
    async function choose(item) {
        if (item?.config) return item;
        const choices = (await list()).map(value => ({ label: value.config.name, description: value.folder.name, value }));
        return (await v.window.showQuickPick(choices, { placeHolder: 'Choose a Luch profile' }))?.value;
    }
    const watcher = v.workspace.createFileSystemWatcher('**/.vscode/launch.json');
    const refresh = () => changed.fire();
    context.subscriptions.push(changed, watcher, watcher.onDidChange(refresh), watcher.onDidCreate(refresh),
        watcher.onDidDelete(refresh), v.workspace.onDidChangeWorkspaceFolders(refresh),
        v.workspace.onDidSaveTextDocument(doc => { if (doc.fileName.endsWith('launch.json')) refresh(); }),
        v.window.registerTreeDataProvider('luch.profiles', {
            onDidChangeTreeData: changed.event, getChildren: list,
            getTreeItem(item) {
                const row = new v.TreeItem(item.config.name);
                row.contextValue = 'profile';
                row.description = (v.workspace.workspaceFolders?.length>1 ? item.folder.name+' · ' : '')+item.config.request;
                row.tooltip = [item.config.name,item.config.device || item.config.server?.kind,item.folder.name,item.config.program].filter(Boolean).join('\n');
                row.iconPath = new v.ThemeIcon(defaults(item.folder) === item.config.name ? 'star-full' : 'debug');
                row.command = { command:'luch.debug.editProfile', title:'Edit', arguments:[item] };
                return row;
            }
        }));
    command('newProfile', async () => {
        const folder = await pickFolder();
        if (!folder) return;
        const choice = await v.window.showQuickPick(templates.map(config => ({label: config.name, config})));
        if (!choice) return;
        const name = await v.window.showInputBox({ prompt: 'Profile name', value: choice.label });
        if (!name) return;
        const item = await save({folder}, {...choice.config, name});
        refresh();
        edit(item);
    });
    command('editProfile', async item => { item = await choose(item); if (item) edit(item); });
    command('duplicate', async item => {
        item = await choose(item);
        if (!item) return;
        const name = await v.window.showInputBox({prompt:'New profile name',value:item.config.name+' (copy)'});
        if (name) { await save({folder:item.folder}, {...item.config,name}); refresh(); }
    });
    command('deleteProfile', async item => {
        item = await choose(item);
        if (item && await v.window.showWarningMessage('Delete '+item.config.name+'?',{modal:true},'Delete') === 'Delete') {
            await save(item, undefined);
            refresh();
        }
    });
    command('setDefault', async item => {
        item = await choose(item);
        if (item) { await context.workspaceState.update('default:'+item.folder.uri.toString(),item.config.name); refresh(); }
    });
    command('debug', async item => { item = await choose(item); if (item) return startProfile(item); });

    function edit(original) {
        trusted();
        let item = original;
        const panel = v.window.createWebviewPanel('luch.profile', item.config.name, v.ViewColumn.Active,
            { enableScripts:true, localResourceRoots:[v.Uri.joinPath(context.extensionUri,'media')] });
        const web = panel.webview;
        web.html=page(web,v.Uri.joinPath(context.extensionUri,'media'),'profile',['profile.js']);
        const send = () => web.postMessage({config:item.config});
        web.onDidReceiveMessage(async msg => {
            try {
                trusted();
                if (!msg || typeof msg.action !== 'string') return;
                if (['ready','revert'].includes(msg.action)) { await send(); return; }
                if (msg.action === 'open') { await v.window.showTextDocument(await document(item.folder)); return; }
                if(msg.action==='browse' && ['program','svdPath','server.configFiles'].includes(msg.field)) {
                    const selected=await v.window.showOpenDialog({defaultUri:item.folder.uri,canSelectMany:msg.field==='server.configFiles',
                        filters:msg.field==='program'?{ELF:['elf']}:msg.field==='svdPath'?{SVD:['svd','xml']}:{OpenOCD:['cfg']}});
                    if(selected?.length) await web.postMessage({field:msg.field,paths:selected.map(uri=>uri.fsPath)});
                    return;
                }
                if (!['apply','debug','check'].includes(msg.action) || !msg.config || typeof msg.config !== 'object' ||
                    JSON.stringify(msg.config).length > 65536) return;
                const cfg = msg.config;
                validate(cfg);
                if (msg.action === 'check') {
                    if(v.debug.activeDebugSession && cfg.server.mode==='external') throw Error('Finish the active session before testing an external GDB endpoint.');
                    const detail=cfg.server.mode==='external'?'Run tool version checks and open a TCP connection to '+cfg.server.gdbAddress+'?':'Check the ARM ELF and run tool version commands on this host?';
                    if(await v.window.showInformationMessage(detail,{modal:true},'Test')!=='Test') return;
                    const details=await preflight(toolDefaults(cfg,item.folder),item.folder.uri.fsPath,v.workspace.getConfiguration('luch.debug').get('javaPath','java'));
                    await v.window.showInformationMessage('Profile check passed',{modal:true,detail:details.join('\n')});
                    return;
                }
                item = await save(item,cfg);
                panel.title = item.config.name;
                refresh();
                await send();
                if (msg.action === 'debug') await startProfile(item);
            } catch (e) { v.window.showErrorMessage(e.message); }
        });
    }
    return { defaults, list, choose, startProfile };
}
module.exports = { profiles, trusted, templates, toolDefaults };
