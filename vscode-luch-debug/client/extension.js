'use strict';
const v = require('vscode');
const { profiles, trusted, templates, toolDefaults } = require('./profiles');
const { liveUi } = require('./live');
const { memoryBrowser } = require('./memory');
const { targetViews } = require('./targetViews');
const { validate } = require('./preflight');
const { openOcdExecutable, cubeSvd } = require('./openocd');

function activate(context) {
    const own = (...items) => context.subscriptions.push(...items);
    const output = v.window.createOutputChannel('Luch Target');
    const changed = new v.EventEmitter(), states = new Map();
    const status = v.window.createStatusBarItem(v.StatusBarAlignment.Left, 35);
    const command = (name, fn) => own(v.commands.registerCommand('luch.debug.'+name, async (...args)=>{
        try { trusted(); return await fn(...args); }
        catch (e) { await v.window.showErrorMessage(e.message); }
    }));
    const session = () => {
        const s=v.debug.activeDebugSession;
        if(s?.type!=='luch') throw Error('Start or select a Luch debug session.');
        return s;
    };
    const active = () => v.debug.activeDebugSession?.type==='luch' ? v.debug.activeDebugSession : undefined;
    const refresh = () => {
        const s=active();
        const info=states.get(s?.id);
        const flags={active:!!s,state:info?.state||'DISCONNECTED',liveAvailable:!!info?.runningRead,
            canWrite:info?.state==='HALTED' && (s?.configuration.device==='STM32F407VG'||info.target==='qemu'),
            targetBusy:!!s && !['HALTED','RUNNING'].includes(info?.state)};
        for(const [key,value] of Object.entries(flags)) v.commands.executeCommand('setContext','luch.debug.'+key,value);
        changed.fire();
        if (!s) { status.hide(); return; }
        status.text='$(debug-alt) '+s.name+' · '+(info?.state||'Connecting');
        status.tooltip=[s.configuration.device || info?.target,info?.ownership,info?.liveReason].filter(Boolean).join(' · ');
        status.command='luch.target.focus';
        status.show();
    };
    const manager=profiles(context,command);
    const leases = new Map();
    function lease(s) {
        const server=s.configuration.server || {};
        if (server.mode==='external') return server.gdbAddress;
        return server.kind==='openocd' ? '127.0.0.1:'+(server.gdbPort||3333) : undefined;
    }
    own(output,changed,status,v.debug.registerDebugAdapterDescriptorFactory('luch',{
        createDebugAdapterDescriptor(s) {
            trusted();
            const jar=v.Uri.joinPath(context.extensionUri,'adapter','target','luch-debug-adapter.jar').fsPath;
            if (!require('node:fs').existsSync(jar)) throw Error('Luch debug adapter missing. Build vscode-luch-debug/adapter with Maven or reinstall the VSIX.');
            const key=lease(s);
            if(key && leases.has(key) && leases.get(key)!==s.id) throw Error('This GDB endpoint already has a Luch session.');
            if(key) leases.set(key,s.id);
            return new v.DebugAdapterExecutable(v.workspace.getConfiguration('luch.debug').get('javaPath','java'),
                ['-jar',jar]);
        }
    }),v.debug.registerDebugConfigurationProvider('luch',{
        provideDebugConfigurations:()=>templates,
        async resolveDebugConfiguration(folder,cfg) {
            trusted();
            if(!cfg.type && folder && v.window.activeTextEditor?.document.languageId==='luch') {
                const profiles=await manager.list();
                cfg=profiles.find(p=>p.folder.uri.toString()===folder.uri.toString() && p.config.name===manager.defaults(folder))?.config || templates[0];
            }
            return cfg.type==='luch' ? toolDefaults(cfg,folder) : cfg;
        },
        async resolveDebugConfigurationWithSubstitutedVariables(folder,cfg) {
            trusted();
            validate(cfg);
            const cwd = cfg.cwd || folder?.uri.fsPath || process.cwd();
            if (cfg.server.kind === 'openocd' && cfg.server.mode === 'managed') {
                cfg = {...cfg, server: {...cfg.server, executable: await openOcdExecutable(cfg.server.executable, cwd)}};
                if (!cfg.svdPath) cfg.svdPath=await cubeSvd(cfg.server.executable,cfg.device);
            }
            if((cfg.flashOnLaunch || cfg.resetMode) && await v.window.showWarningMessage('Start '+cfg.name+
                ' with '+[cfg.flashOnLaunch?'flash programming':'',cfg.resetMode?'target reset':''].filter(Boolean).join(' and ')+'?',
                {modal:true},'Start')!=='Start') return undefined;
            return {...cfg,cwd:cfg.cwd || folder?.uri.fsPath};
        }
    }),v.debug.registerDebugAdapterTrackerFactory('luch',{createDebugAdapterTracker(s){
        const release=()=>{ const key=lease(s); if(leases.get(key)===s.id) leases.delete(key); };
        return {onDidSendMessage(m){if(m.type==='event' && m.event==='output') output.append('['+s.name+'] '+m.body.output);},
            onExit:release,onError:e=>{release();output.appendLine(e.message);}};
    }}),v.debug.onDidChangeActiveDebugSession(refresh),v.debug.onDidTerminateDebugSession(s=>{
        states.delete(s.id);
        if(leases.get(lease(s))===s.id) leases.delete(lease(s));
        refresh();
    }),v.debug.onDidReceiveDebugSessionCustomEvent(e=>{
        if(e.session.type==='luch' && e.event==='luch.target.state') {
            states.set(e.session.id,e.body);
            if(e.session.id===active()?.id) refresh();
        }
    }),v.window.registerTreeDataProvider('luch.target',{
        onDidChangeTreeData:changed.event,getTreeItem:item=>item,getChildren:parent=>{
            if(parent) return parent.children || [];
            const s=active(), info=states.get(s?.id);
            if(!s) return [new v.TreeItem('Disconnected')];
            const cfg=s.configuration;
            function field(label,description,icon,tooltip) {
                const row=new v.TreeItem(label);
                row.description=description;
                row.tooltip=tooltip || [label,description].filter(Boolean).join(' · ');
                row.iconPath=new v.ThemeIcon(icon);
                return row;
            }
            const cpu=field(cfg.device || info?.target || s.name,info?.state || 'Connecting','circuit-board',s.name);
            cpu.id='target:'+s.id;
            cpu.collapsibleState=v.TreeItemCollapsibleState.Collapsed;
            cpu.children=[field('Profile',s.name,'debug'),
                field('Server',[cfg.server?.kind,info?.ownership,cfg.server?.gdbAddress].filter(Boolean).join(' · '),'plug')];
            if(cfg.targetId) cpu.children.push(field('Target ID',cfg.targetId,'tag'));
            if(cfg.program) cpu.children.push(field('ELF',cfg.program.split(/[\\/]/).pop(),'file-binary',cfg.program));
            const mode=info?.runningRead?'Running and halted':info?.ready?'At halt':'Connecting';
            return [cpu,field('Live sampling',mode,'pulse',info?.liveReason)];
        }
    }));
    targetViews(context,command,active,s=>states.get(s?.id),changed);
    require('./diagnostics').diagnostics(context,active,s=>states.get(s?.id),changed);
    require('./rtos-view').rtosView(context,active,s=>states.get(s?.id),changed);
    require('./trace').traceUi(context,command,active);
    command('refresh',async()=>{ const s=session();states.set(s.id,await s.customRequest('luch.getTargetState'));refresh(); });
    command('log',()=>output.show());
    async function buildTask(selected) {
        const tasks=(await v.tasks.fetchTasks()).filter(t=>t.scope?.uri?.toString()===selected.folder?.uri.toString());
        const name=selected.config.preLaunchTask;
        if(name) {
            const task=tasks.find(t=>t.name===name);
            if(!task) throw Error('Build task not found: '+name);
            return task;
        }
        return (await v.window.showQuickPick(tasks.map(task=>({label:task.name,task})),{placeHolder:'Choose the firmware build task'}))?.task;
    }
    command('build',async item=>{
        const selected=item?.config?item:await manager.choose();
        if(!selected) return;
        const task=await buildTask(selected);
        if(task) return v.tasks.executeTask(task);
    });
    command('attach',async()=>{
        const items=(await manager.list()).filter(p=>p.config.request==='attach');
        if(!items.length) throw Error('Create an Attach profile first.');
        const choice=await v.window.showQuickPick(items.map(item=>({label:item.config.name,description:item.folder.name,item})));
        if(choice) return manager.startProfile(choice.item);
    });
    command('stop',()=>v.debug.stopDebugging(session()));
    async function endSession(s) {
        let listener,timer;
        const ended=new Promise((resolve,reject)=>{
            listener=v.debug.onDidTerminateDebugSession(other=>{if(other.id===s.id) resolve();});
            timer=setTimeout(()=>reject(Error('Timed out waiting for the old session to close.')),15000);
        });
        try {await Promise.all([ended,v.debug.stopDebugging(s)]);}
        finally {listener.dispose();clearTimeout(timer);}
    }
    command('restart',async()=>{
        const s=session(), cfg={...s.configuration}, folder=s.workspaceFolder;
        if(await v.window.showWarningMessage('End and restart '+s.name+'?',{modal:true},'Restart')!=='Restart') return;
        await endSession(s);
        return v.debug.startDebugging(folder,cfg);
    });
    command('enableTcl',async()=>{
        const s=session(), cfg=s.configuration;
        if(cfg.device!=='STM32F407VG' || cfg.server?.kind!=='openocd' || cfg.server.mode!=='managed')
            throw Error('Select a managed F4 Discovery launch profile.');
        if(await v.window.showInformationMessage('Restart this session with experimental OpenOCD SRAM sampling?',
            {modal:true,detail:'The sampler reads SRAM over SWD. Timing on the physical board has not been measured.'},'Restart')!=='Restart' || active()?.id!==s.id) return;
        const folder=s.workspaceFolder;
        await endSession(s);
        return v.debug.startDebugging(folder,{...cfg,flashOnLaunch:false,live:{...cfg.live,transport:'openocd-tcl'}});
    });
    memoryBrowser(context,command,active,s=>states.get(s?.id),changed);
    command('writeMemory',async()=>{
        const s=session(), state=await s.customRequest('luch.getTargetState');
        const addr=await v.window.showInputBox({prompt:'SRAM destination',validateInput:addressError}); if(!addr) return;
        const hex=await v.window.showInputBox({prompt:'Hex bytes (up to 256)',validateInput:x=>/^(?:[a-f\d]{2}){1,256}$/i.test(x)?undefined:'Enter pairs of hex digits'});
        if(!hex || await v.window.showWarningMessage('Write '+hex.length/2+' bytes at '+addr+'?',{modal:true},'Write')!=='Write' || s!==active()) return;
        await s.customRequest('luch.memory.write',{address:addr,hex,confirmed:true,generation:state.generation,stopEpoch:state.stopEpoch});
    });
    for(const [id,after] of [['resetHalt','halt'],['resetRun','run']]) command(id,async()=>{
        const s=session();
        if(await v.window.showWarningMessage('Reset target and '+after+'?',{modal:true},'Reset')==='Reset' && s===active())
            await s.customRequest('luch.target.reset',{after});
    });
    async function relaunch(flashOnly) {
        const s=active(), item=s?{folder:s.workspaceFolder,config:s.configuration}:await manager.choose();
        if(!item) return;
        if(item.config.request!=='launch'||item.config.server.kind!=='openocd') throw Error('Select an OpenOCD launch profile.');
        const task=flashOnly?undefined:await buildTask(item);
        if(!flashOnly && !task) return;
        if(s) {
            if(await v.window.showWarningMessage('End the current session before rebuilding?',{modal:true},'End session')!=='End session') return;
            await endSession(s);
        }
        const cfg={...item.config,flashOnLaunch:true,verifyFlash:true,stopOnEntry:true};
        if(task) cfg.preLaunchTask=task.name;
        if(flashOnly) { delete cfg.runToEntryPoint; cfg.__luchFlashOnly=true; }
        await v.debug.startDebugging(item.folder,cfg);
    }
    command('reload',()=>relaunch(false));command('flash',()=>relaunch(true));
    liveUi(context,command);
}
function addressError(value){ return /^(?:0x[0-9a-f]{1,8}|\d{1,10})$/i.test(value)?undefined:'Enter a 32-bit SRAM address'; }
exports.activate=activate;
