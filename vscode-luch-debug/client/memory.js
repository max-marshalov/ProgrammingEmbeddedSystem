'use strict';
const v = require('vscode');
const {page} = require('./webview');

function memoryBrowser(context, command, active, getState, changed) {
    const media = v.Uri.joinPath(context.extensionUri,'media');
    command('memory', async initial => {
        const session=active();
        if (!session) throw Error('Select a Luch session.');
        const panel=v.window.createWebviewPanel('luch.memory','Luch Memory · '+session.name,v.ViewColumn.Beside,
            {enableScripts:true,retainContextWhenHidden:true,localResourceRoots:[media]});
        const web=panel.webview;
        web.html=page(web,media,'memory',['memory.js']);
        let expression=typeof initial==='string'?initial:'0x20000000', offset=0, count=128;
        let running=false, disposed=false, busy=false, serial=0, last;
        const current=()=>!disposed && panel.visible && active()?.id===session.id && v.workspace.isTrusted;
        const post=payload=>!disposed && web.postMessage(payload);
        async function read() {
            if (!current() || busy) return;
            const state=getState(session);
            if (!state?.ready || (state.state!=='HALTED' && !(running && state.state==='RUNNING' && state.runningRead))) {
                last=undefined;
                post({notice:state?.state==='RUNNING'?'Running · enable qualified live refresh to read SRAM.':'Memory unavailable',clear:true});
                return;
            }
            const ticket=serial;
            busy=true;
            try {
                const base=/^(0x[0-9a-f]{1,8}|\d{1,10})$/i.test(expression) ? Number(expression) :
                    Number((await session.customRequest('luch.memory.resolve',{symbol:expression})).address);
                const start=base+offset;
                if (!Number.isSafeInteger(start) || start<0 || start>0xffffffff)
                    throw Error('Address outside the 32-bit target address space.');
                const address='0x'+start.toString(16);
                const result=state.state==='HALTED'
                    ? await session.customRequest('readMemory',{memoryReference:address,count})
                    : await session.customRequest('luch.memory.readRunning',{address,count,generation:state.generation});
                const now=getState(session);
                if (!current() || ticket!==serial || now?.state!==state.state || now.generation!==state.generation || now.stopEpoch!==state.stopEpoch) return;
                const bytes=Buffer.from(result.data || '','base64');
                last={address:result.address,bytes,gen:now.generation,epoch:now.stopEpoch};
                post({page:true,expression,offset,count,address:result.address,bytes:[...bytes],state:now.state,live:running,
                    runningAvailable:!!now.runningRead, time:new Date().toISOString()});
            } catch (e) {
                if (ticket===serial && current()) {last=undefined;post({notice:e.message,clear:true});}
            } finally {
                busy=false;
                if (ticket!==serial && current()) void read();
            }
        }
        function change() {
            serial++;
            last=undefined;
            if (current()) void read();
            else post({notice:'Select this session to inspect its memory.',clear:true});
        }
        const events=[changed.event(change),panel.onDidChangeViewState(change)];
        // Fixed-delay, one in-flight request per visible tab. Running reads are opt-in.
        const timer=setInterval(()=>{if(running && getState(session)?.state==='RUNNING') void read();},1000);
        events.push(web.onDidReceiveMessage(async msg=>{
            if(!current() || typeof msg?.action!=='string') return;
            try {
                if(msg.action==='ready' || msg.action==='refresh') {await read();return;}
                if(msg.action==='live') {running=msg.enabled===true;change();return;}
                if(msg.action==='go') {
                    if(typeof msg.expression!=='string' || !msg.expression.trim() || msg.expression.length>160 ||
                        !Number.isInteger(msg.count) || msg.count<1 || msg.count>256 || !Number.isSafeInteger(msg.offset) || Math.abs(msg.offset)>0xffffffff) return;
                    expression=msg.expression.trim();count=msg.count;offset=msg.offset;change();return;
                }
                if (!last || !['save','write'].includes(msg.action)) return;
                const page=last;
                if (msg.action==='save') {
                    if(!page.bytes.length) throw Error('No readable bytes in this page.');
                    const file=await v.window.showSaveDialog({saveLabel:'Save '+page.bytes.length+' readable bytes',filters:{'Binary dump':['bin']}});
                    if(file && current()) await v.workspace.fs.writeFile(file,page.bytes);
                    return;
                }
                const state=getState(session);
                if (state?.state!=='HALTED' || typeof msg.hex!=='string' || !/^(?:[a-f0-9]{2}){1,256}$/i.test(msg.hex) ||
                    !Number.isInteger(msg.index) || msg.index<0 || msg.index+msg.hex.length/2>page.bytes.length) return;
                const address='0x'+(Number(page.address)+msg.index).toString(16);
                const before=page.bytes.subarray(msg.index,msg.index+msg.hex.length/2).toString('hex');
                if(await v.window.showWarningMessage('Write SRAM at '+address+'?',{modal:true,detail:before+' → '+msg.hex},'Apply')!=='Apply' || !current() || last!==page) return;
                const result=await session.customRequest('luch.memory.write',{address,hex:msg.hex,confirmed:true,generation:page.gen,stopEpoch:page.epoch});
                await read();
                post({notice:result.bytesWritten+' bytes verified at '+address});
            } catch(e) {post({notice:e.message});}
        }));
        panel.onDidDispose(()=>{disposed=true;clearInterval(timer);events.forEach(e=>e.dispose());});
        context.subscriptions.push(panel);
    });
}
module.exports={memoryBrowser};
