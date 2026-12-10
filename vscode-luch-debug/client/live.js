'use strict';
const v = require('vscode');
const {page} = require('./webview');
const {History,plotSample}=require('./history');

function liveUi(context, command) {
    const states = new Map(), views = new Set();
    const active = () => {
        const session = v.debug.activeDebugSession;
        return session?.type === 'luch' ? states.get(session.id) : undefined;
    };
    function stateFor(session) {
        if (!states.has(session.id)) {
            const key = 'live:'+JSON.stringify([session.workspaceFolder?.uri.toString(),session.name]);
            const saved = context.workspaceState.get(key, []);
            const seconds=session.configuration.live?.historySeconds ?? 60;
            states.set(session.id,{session,key,items:saved,revision:0,generation:0,epoch:0,state:'CONNECTING',
                ready:false,paused:false,rows:new Map(),history:new History(seconds),consumers:new Set(),chain:Promise.resolve()});
        }
        return states.get(session.id);
    }
    function model(s, view) {
        if (!s) {view.key=undefined;return {state:'Disconnected',rows:[],plot:view.plot,reset:true};}
        const rows=s.items.map(item=>({...s.rows.get(item.expression),...item}));
        const cfg=s.session.configuration;
        const canEnableTcl=cfg.device==='STM32F407VG' && cfg.server?.kind==='openocd' && cfg.server.mode==='managed' && cfg.live?.transport!=='openocd-tcl';
        const data={rows,sessionId:s.session.id,revision:s.revision,state:s.state,reason:s.reason,canEnableTcl,hz:s.hz,skipped:s.skipped,paused:s.paused,plot:view.plot};
        if (view.plot) {
            const key=s.session.id+':'+s.generation;
            data.reset=view.key!==key || view.cursor<s.history.firstSeq-1;
            data.firstSeq=s.history.firstSeq;
            data.samples=s.history.since(data.reset?0:view.cursor).map(plotSample);
            view.key=key;
            view.cursor=s.history.sequence;
        }
        return data;
    }
    function draw() {
        const s=active();
        for (const view of views) if (view.visible()) view.web.postMessage(model(s,view));
    }
    function queue(s, fn) {
        s.chain=s.chain.then(async()=>{ if(states.has(s.session.id)) await fn(); }).catch(e=>{
            if (states.has(s.session.id)) { s.reason=e.message; draw(); }
        });
        return s.chain;
    }
    function subscriptions() {
        for (const s of states.values()) if (s.ready) queue(s,async()=>{
            const desired = new Set(s===active() ? [...views].filter(x=>x.visible()).map(x=>x.plot?'plot':'view') : []);
            if (!desired.size && s.consumers.size) s.history.markGap();
            for (const key of s.consumers) if (!desired.has(key)) {
                await s.session.customRequest('luch.live.unsubscribe',{subscriptionId:key});
                s.consumers.delete(key);
            }
            for (const key of desired) if (!s.consumers.has(key)) {
                await s.session.customRequest('luch.live.subscribe',{consumerId:key});
                s.consumers.add(key);
            }
        });
        draw();
    }
    function submit(s) {
        const revision=++s.revision, expressions=s.items.filter(r=>r.enabled).map(r=>r.expression);
        s.rows.clear();
        s.history.markGap();
        return queue(s,()=>s.session.customRequest('luch.live.setExpressions',{revision,expressions}));
    }
    async function edit(s, action, expression) {
        const item=s.items.find(r=>r.expression===expression);
        if (action==='edit' && !item) return;
        let items=s.items.map(r=>({...r}));
        if (action==='add' || action==='edit') {
            const editor=v.window.activeTextEditor;
            const text=await v.window.showInputBox({prompt:'Static symbol or read-only expression',value:action==='edit'?expression:
                (editor?.document.getText(editor.selection)?.slice(0,160)||''),
                validateInput:x=>!x.trim()||x.length>160?'Enter 1–160 characters':undefined});
            if (!text) return;
            const expr=text.trim();
            if (items.some(r=>r.expression===expr && r.expression!==expression)) return;
            if (action==='edit' && item) items.find(r=>r.expression===expression).expression=expr;
            else items.push({expression:expr,enabled:true,format:'decimal'});
        } else if (!item) return;
        else if (action==='toggle') items.find(r=>r.expression===expression).enabled=!item.enabled;
        else if (action==='remove') items=items.filter(r=>r.expression!==expression);
        else if (action==='format') {
            const format=await v.window.showQuickPick(['decimal','hex','binary']);
            if (!format) return;
            items.find(r=>r.expression===expression).format=format;
        } else if (action==='expand') {
            for (const suffix of s.rows.get(expression)?.children || []) if (!items.some(r=>r.expression===expression+suffix)) {
                items.push({expression:expression+suffix,enabled:true,format:'decimal'});
            }
        } else if (action==='unit') {
            const unit=await v.window.showInputBox({prompt:'Unit displayed on the plot',value:item.unit||'',validateInput:x=>x.length>24?'Maximum 24 characters':undefined});
            if(unit===undefined) return;
            items.find(r=>r.expression===expression).unit=unit;
        }
        if (items.length>128) throw Error('Up to 128 Live Expressions.');
        if (active()!==s) return;
        s.items=items;
        await context.workspaceState.update(s.key,items);
        if(!['format','unit'].includes(action)) await submit(s);
        draw();
    }
    async function csv(s) {
        if (!s?.history.length) throw Error('No samples in this session.');
        const batches=s.history.since().map(e=>e.batch);
        const file=await v.window.showSaveDialog({filters:{CSV:['csv']},saveLabel:'Export live samples'});
        if (!file) return;
        const quote=x=>'"'+String(x??'').replaceAll('"','""')+'"';
        const rows=['timestamp_utc,elapsed_ms,session,target,generation,state,expression,type,value,address,quality'];
        for(const b of batches) for(const r of b.rows) rows.push([new Date(b.timestamp).toISOString(),b.monotonicMs-batches[0].monotonicMs,s.session.name,s.session.configuration.server.kind,
            b.generation,b.state,r.expression,r.type,r.value,r.address,r.quality].map(quote).join(','));
        await v.workspace.fs.writeFile(file,Buffer.from(rows.join('\r\n')+'\r\n'));
    }
    async function message(msg) {
        if (!v.workspace.isTrusted || !msg || typeof msg.action!=='string') return;
        const s=active();
        if(msg.action==='ready') {subscriptions(); return;}
        if(!s?.ready) return;
        if(['add','edit','toggle','remove','format','unit','expand'].includes(msg.action)) await edit(s,msg.action,msg.expression);
        else if(msg.action==='clear') {
            s.history.clear();
            for (const view of views) view.key=undefined;
            draw();
        }
        else if(msg.action==='csv') await csv(s);
        else if(msg.action==='plot') tab(true);
        else if(msg.action==='memory' && s.rows.get(msg.expression)?.address)
            await v.commands.executeCommand('luch.debug.memory',msg.expression);
        else if(msg.action==='refresh') await s.session.customRequest('luch.live.sampleNow');
        else if(msg.action==='enableTcl') await v.commands.executeCommand('luch.debug.enableTcl');
        else if(msg.action==='pause') {
            const paused=!s.paused;
            await s.session.customRequest('luch.live.setEnabled',{enabled:!paused});
            s.paused=paused; s.history.markGap(); draw();
        }
    }
    function bind(host, plot, visible, onVisible) {
        const web=host.webview, media=v.Uri.joinPath(context.extensionUri,'media');
        web.options={enableScripts:true,localResourceRoots:[media]};
        const view={web,plot,visible,cursor:0}; views.add(view);
        web.html=page(web,media,plot?'plot':'expressions',plot?['plot.js','live.js']:['live.js']);
        const msg=web.onDidReceiveMessage(data=>{
            const s=active();
            if (!visible() || !data) return;
            if (data.action!=='ready' && (!s || s.session.id!==data.sessionId)) return;
            if (['edit','toggle','remove','format','unit','expand','memory'].includes(data.action) &&
                s.revision!==data.revision) return;
            if(data.action==='ready') view.key=undefined;
            message(data).catch(e=>v.window.showErrorMessage(e.message));
        });
        const listener=onVisible(subscriptions);
        host.onDidDispose(()=>{views.delete(view);msg.dispose();listener.dispose();subscriptions();});
        subscriptions();
    }
    function tab(plot) {
        const panel=v.window.createWebviewPanel(plot?'luch.plot':'luch.expressions',plot?'Luch Live Plot':'Luch Live Expressions',
            v.ViewColumn.Beside,{retainContextWhenHidden:true});
        bind(panel,plot,()=>panel.visible,fn=>panel.onDidChangeViewState(fn));
    }
    command('addExpression',()=>message({action:'add'}));
    command('liveTab',()=>tab(false));
    command('plot',()=>tab(true));
    command('export',()=>csv(active()));
    function updateState(s,b) {
        if (s.state!==b.state || s.generation!==b.generation || s.epoch!==b.stopEpoch) {
            if (s.generation!==b.generation) s.rows.clear();
            else for (const row of s.rows.values()) {row.stale=true;row.changed=false;}
            s.history.markGap();
        }
        if (s.generation!==b.generation) s.history.clear();
        Object.assign(s,{state:b.state,epoch:b.stopEpoch,generation:b.generation,reason:b.liveReason});
        if (b.ready && !s.ready) {
            s.ready=true;
            s.paused=s.session.configuration.live?.enabled===false;
            submit(s).then(subscriptions);
        }
    }
    context.subscriptions.push(v.window.registerWebviewViewProvider('luch.live',{
        resolveWebviewView(view) {bind(view,false,()=>view.visible,fn=>view.onDidChangeVisibility(fn));}
    }),v.debug.onDidStartDebugSession(async session=>{
        if(session.type!=='luch') return;
        const s=stateFor(session);
        try {
            const info=await session.customRequest('luch.getTargetState');
            if (states.has(session.id) && !s.ready) {updateState(s,info);draw();}
        } catch(e) {s.reason=e.message;draw();}
    }),v.debug.onDidChangeActiveDebugSession(subscriptions),v.debug.onDidTerminateDebugSession(session=>{
        states.delete(session.id);draw();
    }),v.debug.onDidReceiveDebugSessionCustomEvent(e=>{
        if(e.session.type!=='luch') return;
        const s=states.get(e.session.id), b=e.body;
        if (!s) return;
        if(e.event==='luch.target.state') {
            updateState(s,b);
        } else if(e.event==='luch.live.samples' && b.revision===s.revision && b.generation===s.generation && b.stopEpoch===s.epoch && b.state===s.state) {
            s.hz=b.hz;s.skipped=b.skipped;
            s.rows=new Map(b.rows.map(r=>{
                const old=s.rows.get(r.expression);
                if (r.value===undefined && old?.value!==undefined)
                    return [r.expression,{...old,...r,stale:true,changed:false}];
                return [r.expression,{...r,timestamp:b.timestamp,changed:old?.value!==undefined && old.value!==r.value}];
            }));
            s.history.append(b);
        } else return;
        if(s===active()) draw();
    }));
}
module.exports={liveUi};
