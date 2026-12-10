'use strict';
// Executed by the real VS Code Extension Development Host with an isolated profile.
const v = require('vscode');
const assert = require('node:assert/strict');
const { spawn } = require('node:child_process');
const { once } = require('node:events');
const path = require('node:path');
const fs = require('node:fs/promises');
const readline = require('node:readline');
async function within(p, message, ms=20000) {
    let timer;
    try { return await Promise.race([p,new Promise((_,reject)=>{timer=setTimeout(()=>reject(Error(message)),ms);})]); }
    finally { clearTimeout(timer); }
}
exports.run=async function(){
    const root=path.resolve(__dirname,'../..'), windows=process.platform==='win32';
    const ext=v.extensions.getExtension('luch-lang.vscode-luch-debug');
    assert.ok(ext,'Luch Debug extension discovered');
    await ext.activate();
    assert.ok((await v.commands.getCommands(true)).includes('luch.debug.newProfile'));
    const folder=v.workspace.workspaceFolders[0], elf=path.join(root,'vscode-luch-debug','adapter','target','live-fixture.elf');
    const source=v.Uri.file(path.join(root,'vscode-luch-debug','test','firmware','main.luch'));
    const doc=await v.workspace.openTextDocument(source);
    assert.equal(doc.languageId,'luch');
    const server=spawn(windows?'wsl':'python3',windows?['-d','Ubuntu-22.04','--','python3','vscode-luch-debug/test/host_target.py']:
        ['vscode-luch-debug/test/host_target.py'],{cwd:root,stdio:['pipe','pipe','inherit']});
    const exited=once(server,'exit');
    const lines=readline.createInterface({input:server.stdout});
    const bp=new v.SourceBreakpoint(new v.Location(source,new v.Position(6,0)));
    const events=[];
    let wake=()=>{};
    const tracker=v.debug.registerDebugAdapterTrackerFactory('luch',{createDebugAdapterTracker(){return {
        onDidSendMessage(m){events.push(m);wake();}
    };}});
    async function event(name) {
        const deadline=Date.now()+20000;
        for(;;) {
            const n=events.findIndex(m=>m.type==='event' && m.event===name);
            if(n>=0) return events.splice(n,1)[0].body;
            const remaining=deadline-Date.now();
            if(remaining<=0) throw Error('Timeout waiting for '+name);
            await within(new Promise(resolve=>{wake=resolve;}),'Timeout waiting for '+name,remaining);
        }
    }
    let session;
    try {
        const [port]=await within(once(lines,'line'),'QEMU failed to start');
        assert.match(port,/^\d+$/);
        v.debug.addBreakpoints([bp]);
        const sourceFileMap=windows?{['/mnt/'+root[0].toLowerCase()+'/']:root[0].toUpperCase()+':/'}:{};
        const started=await within(v.debug.startDebugging(folder,{type:'luch',name:'IDE test',request:'attach',
            program:elf,server:{kind:'qemu',mode:'external',gdbAddress:'127.0.0.1:'+port},haltOnAttach:true,sourceFileMap}),'F5 failed');
        assert.ok(started);
        session=v.debug.activeDebugSession;
        const stop=await event('stopped');
        assert.equal(session.type,'luch');
        await session.customRequest('continue',{threadId:stop.threadId});
        const hit=await event('stopped');
        const frame=(await session.customRequest('stackTrace',{threadId:hit.threadId})).stackFrames[0];
        assert.equal(hit.reason,'breakpoint');
        assert.equal(frame.line,7);
        assert.equal((await session.customRequest('evaluate',{expression:'local',frameId:frame.id})).result,'1');
        await v.debug.stopDebugging(session);
        await event('terminated');
        const resultDir=path.join(root,'vscode-luch-debug','.test-host');
        await fs.mkdir(resultDir,{recursive:true});
        await fs.writeFile(path.join(resultDir,'host-result.json'),
            JSON.stringify({vscode:v.version,adapter:session.type,line:frame.line,local:'1',extensionPath:ext.extensionPath,time:new Date().toISOString()}));
        console.log('PASS VS Code F5: native Kotlin adapter, external QEMU, Luch source breakpoint and local value');
    } finally {
        if (session && v.debug.activeDebugSession?.id===session.id) await v.debug.stopDebugging(session);
        v.debug.removeBreakpoints([bp]);
        tracker.dispose(); lines.close(); server.stdin.end('q');
        await within(exited,'External server cleanup timed out');
    }
};
