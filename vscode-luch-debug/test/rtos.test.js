'use strict';
const test=require('node:test');
const assert=require('node:assert/strict');
const net=require('node:net');
const fs=require('node:fs/promises');
const os=require('node:os');
const path=require('node:path');
const {Transaction,descriptor,Contention,TclReader}=require('../client/rtos-wire');
const {Timeline,Recorder,replay,shares}=require('../client/rtos-model');

function fixture() {
    const ram=0x20000000, b=Buffer.alloc(576), meta=Buffer.alloc(96);
    [0x56445452,1,96,7,0x01020304,4,ram,b.length,ram,64,ram+64,256,64,96,2,ram+320,40,4,1000,3]
        .forEach((word,i)=>meta.writeUInt32LE(word,i*4));
    const d=descriptor(meta), boot=0x20000000000001n;
    b.writeUInt32LE(1,4);b.writeBigUInt64LE(boot,8);b.writeUInt32LE(3,16);
    b.writeUInt32LE(256,68);b.writeBigUInt64LE(boot,72);b.writeBigUInt64LE(1n,80);
    b.writeBigUInt64LE(100n,88);b.writeUInt32LE(1,104);b.writeUInt32LE(2,108);b.writeUInt32LE(3,112);
    for(let i=0;i<2;i++){
        const p=128+96*i;b.writeUInt32LE(1+i,p);b.writeUInt16LE(1,p+4);b.writeUInt32LE(8,p+12);
        b.write(i?'Console':'Idle',p+64);
    }
    const reader={async read(addr,count){return Buffer.from(b.subarray(addr-ram,addr-ram+count));}};
    function slot(seq,ticks=101n) {
        const p=320+Number((seq-1n)&3n)*40;
        b.writeUInt32LE(0xfffffffe,p);b.writeUInt16LE(1,p+4);b.writeBigUInt64LE(seq,p+8);
        b.writeBigUInt64LE(ticks,p+16);b.writeUInt32LE(1,p+24);b.writeUInt32LE(2,p+28);
        b.writeUInt32LE(Number(seq&0xffffffffn),32);b.writeUInt32LE(1,36);
    }
    return {ram,b,meta,d,boot:boot.toString(),reader,slot,tx:()=>new Transaction(reader,d)};
}
test('descriptor bounds, independent guards and 64-bit RTDV task metadata',async()=>{
    const f=fixture(), s=await f.tx().snapshot();
    assert.deepEqual(s.tasks.map(t=>t.name),['Idle','Console']);assert.equal(s.boot,f.boot);
    for(const [off,value] of [[4,2],[12,0x20],[32,f.ram-8],[40,f.ram+8],[68,3],[56,0xffffffff]]) {
        const b=Buffer.from(f.meta);b.writeUInt32LE(value,off);assert.throws(()=>descriptor(b));
    }
    f.b.writeUInt32LE(1,64);await assert.rejects(f.tx().snapshot(),Contention);
});
test('reset between any two snapshot RPCs discards the entire capture',async()=>{
    for(let change=2;change<=10;change++) {
        const f=fixture();let calls=0;
        const r={read(a,n){if(++calls===change){f.b.writeUInt32LE(2,0);f.b.writeBigUInt64LE(42n,8);}return f.reader.read(a,n);}};
        await assert.rejects(new Transaction(r,f.d).snapshot(),Contention);
    }
});
test('ring distinguishes head 0 from empty, detects multi-lap losses and torn slots',async()=>{
    const f=fixture();assert.deepEqual(await f.tx().events(f.boot,1n),{events:[]});
    const head=1n<<32n;
    for(let seq=head-3n;seq<=head;seq++)f.slot(seq);
    assert.equal((await f.tx().events(f.boot,head-1n)).events.at(-1).seq,head.toString());
    const gap=await f.tx().events(f.boot,head-9n);assert.equal(gap.to,(head-4n).toString());
    const r={async read(a,n){
        const result=await f.reader.read(a,n);
        if(a===f.d.events && n===160)f.b.writeUInt32LE(0,320);
        return result;
    }};
    await assert.rejects(new Transaction(r,f.d).events(f.boot,head-3n),Contention);
    f.b.writeUInt32LE(1,320+120);await assert.rejects(f.tx().events(f.boot,head),Contention);
});
test('model separates waiting from assigned context, gaps from counters and u64 times from host time',async()=>{
    const f=fixture(), s=await f.tx().snapshot(), m=new Timeline();
    const big=90071992547409930n;s.ticks=String(big);s.tasks[0].time=String(big-1n);
    m.apply({type:'session',descriptor:f.d,boot:s.boot});
    m.apply({type:'snapshot',data:s,baseline:true});
    const event=(seq,type,a,b)=>({seq:String(seq),ticks:String(big+1n),type,flags:0,a,b,c:0});
    m.apply({type:'events',boot:s.boot,events:[event(1,2,1,2|(1<<16)),event(2,1,1,2)]});
    assert.equal(m.current,2);assert.equal(m.open.get('state1').value,'Waiting');
    const s2=structuredClone(s);s2.no='2';s2.ticks=String(big+10n);s2.tasks[0].time=String(big+2n);
    m.apply({type:'gap',reason:'overrun',from:'3',to:'10'});
    assert.equal(m.open.size,0);assert.equal(m.counts.missed,'8');
    m.apply({type:'snapshot',data:s2,baseline:true});assert.equal(m.metrics[1],30);
    assert.deepEqual(shares(s,s),{});s2.flags=0;assert.deepEqual(shares(s,s2),{});
    m.apply({type:'session',reason:'Halt'});assert.deepEqual(m.metrics,{});
});
test('dashboard uses target counter intervals, idle flag, and separate clock epochs',async()=>{
    const f=fixture(), s=await f.tx().snapshot(), m=new Timeline();
    const base=2n**54n;
    s.tasks[1].flags|=32; // Use the firmware flag even when a different task is named Idle.
    function sample(no,ticks,times,switches,baseline=false) {
        const data=structuredClone(s);
        data.no=String(no);data.ticks=String(base+BigInt(ticks));
        data.tasks.forEach((t,i)=>{t.time=String(base+BigInt(times[i]));t.switches=String(base+BigInt(switches[i]));});
        m.apply({type:'snapshot',data,baseline});
    }
    m.apply({type:'session',descriptor:f.d,boot:s.boot});
    sample(1,0,[0,0],[0,0],true);
    sample(2,100,[35,65],[1,2]);
    sample(2,100,[35,65],[1,2]);
    assert.deepEqual(m.view().intervals,[{start:String(base),end:String(base+100n),
        load:35,shares:{1:35,2:65},rate:30}]);
    m.apply({type:'diagnostic',reason:'Transport disconnected'});
    sample(3,200,[100,100],[2,3],true);
    s.tasks[1].flags=0;
    sample(4,300,[120,180],[3,4]);
    assert.equal(m.intervals[1].start,String(base+200n));
    assert.equal(m.intervals[1].load,null);
    assert.equal(m.intervals[1].rate,null);
    assert.deepEqual(m.intervals[1].shares,{1:20});
    sample(5,40000,[20000,20000],[30,40]);
    assert.equal(m.intervals.length,1);
    m.apply({type:'session',descriptor:f.d,boot:'10'});
    assert.deepEqual(m.view().intervals,[]);
});
test('JSONL segments start at a baseline and replay a truncated final line with a diagnostic',async t=>{
    const dir=await fs.mkdtemp(path.join(os.tmpdir(),'luch-rtos-'));
    t.after(()=>fs.rm(dir,{recursive:true,force:true}));
    const file=path.join(dir,'sample.jsonl'), f=fixture(),s=await f.tx().snapshot();
    const w=new Recorder(file,assert.fail);
    w.write({type:'session',format_version:1,descriptor:f.d,boot:s.boot});
    w.write({type:'snapshot',baseline:true,data:s});await w.close();
    await fs.appendFile(file,'\n  \n{"type":"even');
    const m=new Timeline();assert.match(await replay(file,r=>m.apply(r)),/Incomplete/);
    assert.equal(m.snapshot.tasks[1].name,'Console');
    await fs.writeFile(file,JSON.stringify({type:'session',format_version:1,descriptor:f.d,boot:s.boot})+'\n');
    await assert.rejects(replay(file,()=>{}),/baseline/);
});
test('Tcl accepts fragmented frames, rejects malformed or multiple replies and closes on timeout',async t=>{
    let response;
    const sockets=new Set(), requests=[];
    const server=net.createServer(sock=>{
        sockets.add(sock);
        sock.on('close',()=>sockets.delete(sock));
        let input='';
        sock.on('data',msg=>{
            input+=msg.toString();
            if(!input.endsWith('\x1a')) return;
            requests.push(input);input='';
            response(sock);
        });
    });
    t.after(()=>{
        for(const sock of sockets) sock.destroy();
        server.close();
    });
    await new Promise(ok=>server.listen(0,'127.0.0.1',ok));
    const client=()=>new TclReader(server.address().port,'chip.cpu');
    response=s=>{s.write('0x1234');setTimeout(()=>s.write('5678\x1a'),5);};
    let r=client();assert.equal((await r.read(0x20000000,4,performance.now()+500)).readUInt32LE(),0x12345678);r.close();
    for(const reply of ['','bad','1\x1a2']){
        response=s=>s.write(reply+'\x1a');r=client();
        await assert.rejects(r.read(0x20000000,4,performance.now()+500));assert.equal(r.closed,true);
    }
    response=()=>{};r=client();await assert.rejects(r.read(0x20000000,4,performance.now()+40),/timeout/i);
    assert.equal(r.closed,true);
    assert.deepEqual(requests,Array(5).fill('chip.cpu read_memory 0x20000000 32 1\x1a'));
});
test('task labels are bounded to 24 bytes even without NUL or valid UTF-8',async()=>{
    const f=fixture();
    f.b.fill(65,192,216);
    f.b[288]=255;
    const {tasks}=await f.tx().snapshot();
    assert.equal(tasks[0].name,'A'.repeat(24));
    assert.equal(tasks[1].name,'\ufffdonsole');
});
