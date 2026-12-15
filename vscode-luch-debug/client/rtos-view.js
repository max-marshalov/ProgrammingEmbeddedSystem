'use strict';
const v = require('vscode');
const {page} = require('./webview');
const {elfDescriptor,TclReader,Transaction,Contention,hex} = require('./rtos-wire');
const {Timeline,Recorder,records} = require('./rtos-model');

const settings = {snapshotMs:100,eventMs:20,transactionMs:250,maxEvents:32};
const wall = () => performance.now();

async function withDeadline(operation,label) {
    let timer;
    try {
        return await Promise.race([operation,new Promise((_,reject)=>{
            timer=setTimeout(()=>reject(Error(label+' timed out')),3000);
        })]);
    } finally {clearTimeout(timer);}
}

function rtosView(context,active,status,changed) {
    const media=v.Uri.joinPath(context.extensionUri,'media');
    let panel, key, revision=0, timer, busy=false, reader, image;
    let live=new Timeline(), offline, recorder, halted, snapshotAt, nextSnapshot=0;
    let state='Disconnected', reason='', recordError='', haltedAt='', gate, lastState, lastSession;
    let failures=0, publishedAt=0, disposed=false, playbackTimer, handshake;
    function send(force=false) {
        if(!panel?.visible || (!force && wall()-publishedAt<90)) return;
        publishedAt=wall();
        const model=offline?.model || live;
        panel.webview.postMessage({type:'display',...model.view(),state:offline?'Replay':state,
            reason:offline?offline.note:reason,recordError,halted:offline?null:halted,age:offline?null:snapshotAt,
            recording:recorder?(recorder.pending?'Preparing':'Recording'):'',offline:!!offline,
            playing:!!offline?.playing,end:!!offline?.done});
    }
    function closeReader() {reader?.close(); reader=null; image=null;handshake=undefined;}
    function emit(record) {
        live.apply(record);
        if(recorder && !recorder.pending) recorder.write(record);
    }
    function schedule(delay=0) {
        clearTimeout(timer);
        if(!disposed && !busy && (recorder || panel?.visible && !offline)) timer=setTimeout(poll,delay);
    }
    function refresh() {
        const session=active(), info=status(session);
        const newKey=[session?.id,info?.generation,info?.state,info?.ready,info?.stopEpoch].join('/');
        if(newKey!==key) {
            revision++;closeReader();key=newKey;failures=0;haltedAt='';nextSnapshot=0;
            if(lastSession!==session?.id) {
                if(recorder) recorder.pending=true;
                live=new Timeline();halted=null;snapshotAt=null;lastState=null;
            }
            if(info?.state==='HALTED') {
                emit({type:'session',reason:'Halt'});gate='halt';state='Halted';
            } else if(info?.state==='RUNNING') {
                if(lastState==='HALTED' || gate==='halt') gate='resume';
                emit({type:'session',reason:gate?'Resume':'Connect'});halted=null;state='Resynchronizing';
            } else {
                gate=undefined;state=session?'Connecting':'Disconnected';
                live.boundary(state);
            }
            lastState=info?.state;lastSession=session?.id;reason='';send(true);
        }
        schedule();
    }
    function header(s,why) {
        const descriptor={...image.descriptor};
        for(const k of ['ram','ctl','snap','events']) descriptor[k]=hex(descriptor[k]);
        return {type:'session',format_version:1,boot:s.boot,descriptor,settings,
            time_unit:'target ticks',reason:why};
    }
    async function poll() {
        if(busy || disposed) return;
        busy=true;
        const stamp=revision, session=active(), info=status(session);
        const valid=()=>stamp===revision && !disposed;
        let delay=20;
        try {
            if(!session || !info?.ready) {delay=800;return;}
            if(info.state==='HALTED') {
                delay=500;
                if(haltedAt===key) return;
                halted=null;
                const result=await withDeadline(session.customRequest('luch.rtos.snapshot'),'RTOS snapshot');
                if(valid()) {halted=result;haltedAt=key;reason='';state='Halted';send(true);}
                return;
            }
            if(info.state!=='RUNNING') {delay=500;return;}
            const target=session.configuration.server?.rtosTarget;
            if(!target || !info.rtosPort || !info.elf) {
                state=info.rtosError?'Error':'Unsupported';reason=info.rtosError||'This profile supports RTOS inspection at halt.';delay=1000;return;
            }
            if(!reader) {
                const elf=await withDeadline(elfDescriptor(info.elf),'ELF descriptor');
                if(!valid()) return;
                const server=session.configuration.server;
                const host=server.mode==='external'?server.gdbAddress.slice(0,server.gdbAddress.lastIndexOf(':')).replace(/^\[|\]$/g,''):undefined;
                reader=new TclReader(info.rtosPort,target,host);
                const bytes=await reader.read(elf.addr,elf.bytes.length,wall()+settings.transactionMs);
                if(!valid()) return;
                if(!bytes.equals(elf.bytes)) throw Error('RTDV descriptor differs from the ELF on this target');
                image=elf;
                const tx=new Transaction(reader,image.descriptor);
                handshake=await tx.consistent(async life=>({boot:life.boot,heartbeat:await tx.word(image.descriptor.ctl+40)}));
                if(!valid()) return;
            }
            const tx=new Transaction(reader,image.descriptor,settings.transactionMs);
            if(wall()>=nextSnapshot || live.next===undefined || recorder?.pending) {
                const s=await tx.snapshot();
                if(!valid()) return;
                if(live.boot && live.boot!==s.boot && live.build) {
                    if(recorder) recorder.pending=true;
                    live.boundary('Reset');live.boot=undefined;
                    closeReader();gate=undefined;reason='Checking new boot';return;
                }
                if(gate && (typeof gate!=='object' || gate.boot!==s.boot)) gate={boot:s.boot,min:BigInt(s.no)+2n};
                if(handshake) {
                    if(s.boot!==handshake.boot) {closeReader();return;}
                    const hb=await tx.word(image.descriptor.ctl+40);
                    if(!valid()) return;
                    if(handshake.no===undefined) handshake.no=s.no;
                    if(hb===handshake.heartbeat || BigInt(s.no)<=BigInt(handshake.no)) {
                        state='Resynchronizing';reason='Waiting for the publisher heartbeat';delay=settings.snapshotMs;return;
                    }
                    handshake=undefined;
                }
                if(gate && BigInt(s.no)<gate.min) {
                    state='Resynchronizing';reason='Waiting for a new capture after resume';delay=settings.snapshotMs;return;
                }
                gate=undefined;
                const baseline=live.next===undefined || !!recorder?.pending || !live.boot;
                if(!live.boot || recorder?.pending) {
                    if(recorder) recorder.pending=false;
                    emit(header(s,live.boot?'Recording baseline':'Connect'));
                }
                if(baseline || live.snapshot?.no!==s.no) {
                    emit({type:'snapshot',baseline,data:s});snapshotAt=Date.now();
                }
                nextSnapshot=wall()+settings.snapshotMs;
                if(!(s.flags&2)) {
                    if(live.next!==undefined) emit({type:'gap',reason:'Target marked trace invalid'});
                    state='Resynchronizing';reason='Target marked trace invalid';delay=settings.snapshotMs;return;
                }
            } else {
                const result=await tx.events(live.boot,live.next,settings.maxEvents);
                if(!valid()) return;
                if(result.gap) {
                    emit({type:'gap',reason:result.gap,from:result.from,to:result.to});
                    state='Resynchronizing';reason=result.gap;nextSnapshot=0;return;
                }
                if(result.events.length) emit({type:'events',boot:live.boot,events:result.events});
            }
            failures=0;state='Running';reason='';
        } catch(e) {
            if(!valid()) return;
            const msg=e.message;
            // A publisher may overlap a read. Retry on later polls, never spin on a halted guard.
            if(e instanceof Contention && ++failures<3) {delay=10;return;}
            const contention=e instanceof Contention;
            if(reason!==msg || live.next!==undefined) emit({type:contention?'gap':'diagnostic',reason:msg});
            state=info?.state==='HALTED'?'Halted':contention?'Resynchronizing':
                /descriptor|ELF|RTDV sizes/.test(msg)?'Unsupported':'Error';
            reason=msg;closeReader();nextSnapshot=0;delay=contention?100:800;
        } finally {
            busy=false;send();schedule(valid()?delay:0);
        }
    }
    async function stopRecording() {
        const previous=recorder;recorder=null;
        if(previous) await previous.close();
        send(true);schedule();
    }
    async function closePlayback() {
        clearTimeout(playbackTimer);const old=offline;offline=null;
        if(old) await old.stream.return();
    }
    async function advance(file) {
        if(file.reading || file.done) return;
        file.reading=true;
        const from=file.model.through,boot=file.model.boot;
        try {
            for(let i=0;i<256;i++) {
                const r=await file.stream.next();
                if(file!==offline) return;
                if(r.done) {file.note=r.value||'End of recording';file.done=true;break;}
                file.model.apply(r.value);
                if(file.model.snapshot && (!from || file.model.boot!==boot ||
                    BigInt(file.model.through||0)-BigInt(from)>=BigInt(Math.ceil(file.model.hz/4))))break;
            }
        } catch(e) {file.done=true;file.note=e.message;await file.stream.return();}
        finally {
            file.reading=false;
            if(file===offline) {
                if(file.done)file.playing=false;
                send(true);
                if(file.playing)playbackTimer=setTimeout(()=>advance(file),250);
            }
        }
    }
    async function action(message) {
        if(message.type==='ready') {send(true);schedule();return;}
        if(message.type==='stop') return stopRecording();
        if(message.type==='back') {await closePlayback();send(true);schedule();return;}
        if(message.type==='next' && offline) return advance(offline);
        if(message.type==='play' && offline) {
            offline.playing=!offline.playing;clearTimeout(playbackTimer);send(true);
            if(offline.playing) await advance(offline);
            return;
        }
        if(message.type==='record' && !recorder && !offline) {
            const uri=await v.window.showSaveDialog({filters:{'RTOS recording':['jsonl']}});
            if(!uri || recorder || offline || disposed) return;
            recordError='';
            recorder=new Recorder(uri.fsPath,msg=>{recordError=msg;recorder=null;send(true);schedule();});
            send(true);schedule();
        } else if(message.type==='replay' && !recorder) {
            const uris=await v.window.showOpenDialog({canSelectMany:false,filters:{'RTOS recording':['jsonl']}});
            if(!uris?.length || recorder || disposed) return;
            await closePlayback();
            if(recorder || disposed) return;
            offline={model:new Timeline(),stream:records(uris[0].fsPath),note:''};
            await advance(offline);
        }
    }
    context.subscriptions.push(changed.event(refresh),v.window.registerWebviewViewProvider('luch.rtos',{
        resolveWebviewView(view) {
            panel=view;
            view.webview.options={enableScripts:true,localResourceRoots:[media]};
            view.webview.html=page(view.webview,media,'rtos',['rtos.js']);
            view.webview.onDidReceiveMessage(m=>action(m).catch(e=>v.window.showErrorMessage(e.message)));
            view.onDidChangeVisibility(()=>{if(view.visible) {refresh();send(true);}});
            view.onDidDispose(()=>{if(panel===view) panel=null;});
            refresh();
        }
    }),{dispose(){disposed=true;revision++;clearTimeout(timer);closeReader();void closePlayback();void stopRecording();}});
}
module.exports={rtosView};
