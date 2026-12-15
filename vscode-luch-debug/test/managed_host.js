'use strict';
// Native Extension Host with the project toolchain and a managed QEMU.
const v = require('vscode');
const assert = require('node:assert/strict');
const path = require('node:path');
const fs = require('node:fs/promises');

exports.run = async function () {
    const root=path.resolve(__dirname,'../..');
    const extension=v.extensions.getExtension('luch-lang.vscode-luch-debug');
    await extension.activate();
    const folder=v.workspace.workspaceFolders[0];
    const source=v.Uri.file(path.join(__dirname,'firmware','main.luch'));
    const bp=new v.SourceBreakpoint(new v.Location(source,new v.Position(6,0)));
    const loopBreakpoint=new v.SourceBreakpoint(new v.Location(source,new v.Position(12,0)));
    const stops=[], samples=[], requests=new Set();
    const memoryRequests=new Map();
    let resolvedAddress, memoryData;
    let session;
    const tracker=v.debug.registerDebugAdapterTrackerFactory('luch',{createDebugAdapterTracker(s){
        session=s;
        return {onWillReceiveMessage(m){
            if(m.type!=='request') return;
            requests.add(m.command);
            if(m.command==='luch.memory.resolve' || m.command==='readMemory') memoryRequests.set(m.seq,m.arguments);
        },onDidSendMessage(m){
            if(m.type==='response' && memoryRequests.has(m.request_seq)) {
                const args=memoryRequests.get(m.request_seq);
                memoryRequests.delete(m.request_seq);
                if(m.success && args.symbol==='sample.values[1]') resolvedAddress=m.body.address;
                if(m.success && resolvedAddress && args.memoryReference===resolvedAddress) memoryData=m.body.data;
            }
            if(m.event==='stopped') stops.push(m.body);
            if(m.event==='luch.live.samples' && m.body.state==='RUNNING' && m.body.revision===100)
                samples.push(m.body.rows[0].value);
        }};
    }});
    async function stopped() {
        const deadline=Date.now()+20000;
        while(!stops.length && Date.now()<deadline) await new Promise(resolve=>setTimeout(resolve,30));
        assert.ok(stops.length,'Missing stopped event');
        return stops.shift();
    }
    try {
        v.debug.addBreakpoints([bp]);
        const config=v.workspace.getConfiguration('launch',folder.uri).get('configurations').find(c=>c.name==='Luch · QEMU (Live Expressions)');
        assert.ok(await v.commands.executeCommand('luch.debug.debug',{folder,config}));
        const entry=await stopped();
        assert.equal(session.type,'luch');
        const containers=extension.packageJSON.contributes.views;
        assert.ok(containers['luch-rtos'].some(view=>view.id==='luch.rtos'));
        const views=containers['luch-debug'].map(view=>view.id);
        for(const view of ['luch.registers','luch.live','luch.sfr','luch.fault','luch.trace']) assert.ok(views.includes(view),view);
        await v.commands.executeCommand('luch.rtos.focus');
        await v.commands.executeCommand('luch.fault.focus');
        await v.commands.executeCommand('luch.trace.focus');
        await v.commands.executeCommand('luch.registers.focus');
        await v.commands.executeCommand('luch.live.focus');
        const viewDeadline=Date.now()+10000;
        while((!requests.has('luch.registers.list')||!requests.has('luch.live.subscribe')) && Date.now()<viewDeadline)
            await new Promise(resolve=>setTimeout(resolve,30));
        assert.ok(requests.has('luch.registers.list'),'CPU Registers requested from the selected adapter');
        assert.ok(requests.has('luch.live.subscribe'),'Live Expressions subscribed to the selected adapter');
        const stack=async stop=>(await session.customRequest('stackTrace',{threadId:stop.threadId})).stackFrames[0];
        assert.equal((await stack(entry)).name,'main');
        assert.equal((await session.customRequest('luch.getCapabilities')).runningRead,true);
        await session.customRequest('continue',{threadId:entry.threadId});
        const frame=await stack(await stopped());
        assert.equal(frame.line,7);
        assert.equal((await session.customRequest('evaluate',{expression:'local',frameId:frame.id})).result,'1');
        await v.commands.executeCommand('luch.debug.memory','sample.values[1]');
        const memoryDeadline=Date.now()+10000;
        while (!memoryData && Date.now()<memoryDeadline)
            await new Promise(resolve=>setTimeout(resolve,30));
        assert.ok(memoryData,'Memory view did not read the selected symbol');
        assert.equal(Buffer.from(memoryData,'base64').readUInt32LE(0),29);
        v.debug.removeBreakpoints([bp]);
        // Wait until VS Code has applied its breakpoint change before continuing.
        await session.customRequest('setBreakpoints',{source:{path:source.fsPath},breakpoints:[]});
        await session.customRequest('luch.live.setExpressions',{revision:100,expressions:['counter']});
        await session.customRequest('luch.live.subscribe',{consumerId:'plot'});
        await session.customRequest('continue',{threadId:entry.threadId});
        const deadline=Date.now()+10000;
        while(samples.length<2 && Date.now()<deadline) await new Promise(resolve=>setTimeout(resolve,30));
        assert.ok(samples.length>=2 && Number(samples[1])>Number(samples[0]),'Expected a changing live counter');
        v.debug.addBreakpoints([loopBreakpoint]);
        const hit=await stopped();
        assert.equal(hit.reason,'breakpoint');
        const loopFrame=await stack(hit);
        assert.equal(loopFrame.line,13);
        const resultDir=path.join(root,'vscode-luch-debug','.test-host');
        await fs.mkdir(resultDir,{recursive:true});
        await fs.writeFile(path.join(resultDir,'managed-'+process.platform+'-result.json'),
            JSON.stringify({vscode:v.version,extension:extension.extensionPath,entry:'main',line:frame.line,local:'1',counter:samples.slice(0,2),runningBreakpointLine:loopFrame.line,qmp:true,time:new Date().toISOString()}));
    } finally {
        try {
            if(session) await v.debug.stopDebugging(session);
        } finally {
            tracker.dispose();
            v.debug.removeBreakpoints([bp,loopBreakpoint]);
        }
    }
};
