'use strict';
const net=require('node:net');
const {StringDecoder}=require('node:string_decoder');
const {ItmDecoder}=require('./traceDecoder');

function traceUi(context,command,active,v=require('vscode')) {
    const changed=new v.EventEmitter(), sessions=new Map();
    const refresh=()=>changed.fire();
    function stop(session) {
        const state=sessions.get(session?.id);
        state?.socket?.destroy();
    }
    context.subscriptions.push(changed,v.window.registerTreeDataProvider('luch.trace',{
        onDidChangeTreeData:changed.event,getTreeItem:r=>r,getChildren:()=>{
            const state=sessions.get(active()?.id);
            if(!state) return [new v.TreeItem('Connect a trace source to capture telemetry')];
            return [new v.TreeItem(state.status+' · '+state.bytes+' bytes · '+state.evicted+' older rows discarded'),
                ...state.rows.map(line=>new v.TreeItem(line)),
                ...(state.partial?[new v.TreeItem(state.partial)]:[])];
        }
    }),v.debug.onDidChangeActiveDebugSession(refresh),v.debug.onDidTerminateDebugSession(s=>{
        stop(s);sessions.delete(s.id);refresh();
    }),{dispose(){for(const state of sessions.values()) state.socket.destroy();sessions.clear();}});
    command('stopTrace',async()=>{
        const session=active();
        const state=sessions.get(session?.id);
        try {
            if(state?.managed) {
                await session.customRequest('luch.trace.stop');
                state.managed=false;
            }
        } finally { state?.socket.destroy(); }
    });
    command('startTrace',async()=>{
        const session=active();
        if(!session) return;
        const kind=await v.window.showQuickPick(['RTT (UTF-8)','SWO (ITM / DWT)'],{placeHolder:'Trace source'});
        if(!kind) return;
        const swo=kind.startsWith('SWO');
        const cfg=session.configuration;
        const canConfigure=cfg.server?.kind==='openocd' && cfg.server.mode==='managed' && cfg.device==='STM32F407VG';
        const setup=canConfigure?await v.window.showQuickPick(['Configure paused F4 via OpenOCD','Connect to existing TCP stream']):'Connect to existing TCP stream';
        if(!setup) return;
        const managed=setup.startsWith('Configure');
        let port,clockHz=0,baud=0;
        if(!managed) {
            port=await v.window.showInputBox({prompt:'Local trace TCP port',value:swo?'3443':'9090',
                validateInput:s=>/^\d+$/.test(s)&&Number(s)>0&&Number(s)<=65535?undefined:'Enter a port between 1 and 65535'});
            if(!port) return;
        } else if(swo) {
            async function frequency(prompt,value,max) {
                return Number(await v.window.showInputBox({prompt,value,validateInput:s=>/^\d+$/.test(s)&&Number(s)>0&&Number(s)<=max?undefined:'Enter a frequency in Hz, up to '+max}));
            }
            clockHz=await frequency('Trace clock (Hz)','16000000',168000000);
            if(!clockHz) return;
            baud=await frequency('SWO bitrate (Hz)','2000000',clockHz);
            if(!baud) return;
        }
        let decoder;
        if(swo) {
            const filter=await v.window.showInputBox({prompt:'ITM stimulus port (blank for all)',value:'',
                validateInput:s=>s==='' || (/^\d+$/.test(s)&&Number(s)<=31)?undefined:'Enter 0–31 or leave blank'});
            if(filter===undefined) return;
            decoder=new ItmDecoder(filter===''?undefined:Number(filter));
        }
        if(active()?.id!==session.id) return;
        if(sessions.get(session.id)?.managed) throw Error('Pause the target and stop the previous trace capture first.');
        if(managed) ({port}=await session.customRequest('luch.trace.start',{source:swo?'swo':'rtt',clockHz,baud}));
        if(!v.debug.activeDebugSession || active()?.id!==session.id) {
            if(managed) await session.customRequest('luch.trace.stop');
            return;
        }
        stop(session);
        const socket=net.createConnection({host:'127.0.0.1',port:Number(port)});
        const state={socket,managed,status:'Connecting',rows:[],bytes:0,evicted:0};
        sessions.set(session.id,state);
        const utf8=new StringDecoder('utf8');
        let tail='',dirty=true;
        const timer=setInterval(()=>{if(dirty){dirty=false;refresh();}},200);
        function row(line) {
            if(state.rows.length===256){state.rows.shift();state.evicted++;}
            state.rows.push(new Date().toISOString().slice(11,23)+' UTC · '+line);
            dirty=true;
        }
        socket.setTimeout(4000);
        socket.once('timeout',()=>socket.destroy(Error('Trace connection timed out')));
        socket.once('connect',()=>{
            socket.setTimeout(0);
            state.status=swo?'SWO connected · waiting for first byte':'Receiving RTT';dirty=true;
        });
        socket.on('data',data=>{
            state.bytes+=data.length;dirty=true;
            if(swo) {
                decoder.push(data,row);
                state.status=decoder.synced?'Receiving SWO':'Receiving SWO · waiting for ITM sync';
            }
            else {
                tail+=utf8.write(data);
                let newline;
                while((newline=tail.indexOf('\n'))!==-1 || tail.length>=512) {
                    const complete=newline>=0 && newline<512;
                    const size=complete?newline:512;
                    row(tail.slice(0,size).replace(/\r$/,''));tail=tail.slice(size+(complete?1:0));
                }
                state.partial=tail;
            }
        });
        socket.on('error',e=>row(e.message));
        socket.once('close',()=>{
            clearInterval(timer);
            if(!swo && (tail+=utf8.end())) row(tail);
            state.partial='';
            state.status='Disconnected';refresh();
        });
        refresh();
    });
}
module.exports={traceUi};
