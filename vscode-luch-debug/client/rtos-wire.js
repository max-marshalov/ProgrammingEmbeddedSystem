'use strict';
const net = require('node:net');
const fs = require('node:fs/promises');
const {performance} = require('node:perf_hooks');

function check(ok, reason) { if (!ok) throw Error(reason); }
function inside(address, bytes, base, size) {
    return Number.isSafeInteger(address) && Number.isSafeInteger(bytes) && bytes > 0 &&
        address >= base && address + bytes <= base + size;
}
const inRam = (a,n) => inside(a,n,0x20000000,128*1024);
const inRom = (a,n) => inside(a,n,0x08000000,1024*1024);
const hex = n => '0x'+n.toString(16);
const u32 = (b,o) => b.readUInt32LE(o);
const u64 = (b,o) => b.readBigUInt64LE(o);

// Resolve an exported object from the ELF32 symbol and section tables, without GDB.
async function elfDescriptor(path) {
    const b = await fs.readFile(path);
    check(b.length>=52 && b.readUInt32BE(0)===0x7f454c46 && b[4]===1 && b[5]===1 &&
        b.readUInt16LE(18)===40 && b.readUInt16LE(46)===40,'Expected 32-bit little-endian ARM ELF');
    const sections=u32(b,32), count=b.readUInt16LE(48);
    check(inside(sections,40*count,0,b.length),'Invalid ELF section table');
    const section = i => { check(i<count,'Invalid section index'); return sections+40*i; };
    for(let i=0;i<count;i++) {
        const s=section(i);
        if(u32(b,s+4)!==2) continue;
        const start=u32(b,s+16), size=u32(b,s+20), strings=section(u32(b,s+24));
        const names=u32(b,strings+16), length=u32(b,strings+20);
        check(u32(b,s+36)===16 && size%16===0 && inside(start,size,0,b.length) &&
            inside(names,length,0,b.length),'Invalid ELF symbol table');
        for(let p=start;p<start+size;p+=16) {
            const name=u32(b,p);
            if(name+16>length || b.toString('ascii',names+name,names+name+16)!=='rtos_debug_info\0') continue;
            const addr=u32(b,p+4), owner=section(b.readUInt16LE(p+14)), n=u32(b,p+8);
            check(n===96 && (b[p+12]&15)===1 && addr%8===0 && (inRam(addr,n)||inRom(addr,n)) &&
                inside(addr,n,u32(b,owner+12),u32(b,owner+20)), 'Invalid RTDV ELF object');
            const offset=u32(b,owner+16)+addr-u32(b,owner+12);
            check(inside(offset,n,0,b.length),'Truncated RTDV ELF object');
            const bytes=b.subarray(offset,offset+n);
            return {addr,bytes,descriptor:descriptor(bytes)};
        }
    }
    throw Error('This ELF has no rtos_debug_info. HALT inspection remains available.');
}

function descriptor(b) {
    check(b.length===96 && u32(b,0)===0x56445452 && b.readUInt16LE(4)===1 &&
        b.readUInt16LE(6)===0 && u32(b,8)===96 && (u32(b,12)&~7)===0 && (u32(b,12)&3)===3 &&
        u32(b,16)===0x01020304 && u32(b,20)===4,'Unsupported RTDV descriptor');
    const [ram,bytes,ctl,ctlBytes,snap,snapBytes,header,task,tasks,events,stride,capacity,hz,clocks]=
        Array.from({length:14},(_,i)=>u32(b,24+4*i));
    check(inRam(ram,bytes) && ctlBytes===64 && header===64 && task===96 && stride===40 &&
        tasks>0 && snapBytes>=64+96*tasks && capacity>=2 && (capacity&(capacity-1))===0 && hz>0,'Invalid RTDV sizes');
    const regions=[[ctl,64],[snap,snapBytes],[events,stride*capacity]].sort((a,b)=>a[0]-b[0]);
    let end=ram;
    for(const [a,n] of regions) {
        check(a%8===0 && a>=end && inside(a,n,ram,bytes),'Overlapping or out-of-range RTDV area');
        end=a+n;
    }
    return {ram,bytes,ctl,snap,snapBytes,tasks,events,capacity,hz,clocks,features:u32(b,12),build:b.toString('hex',80,96)};
}

class TclReader {
    constructor(port,target,host='127.0.0.1') {
        check(Number.isInteger(port)&&port>0&&port<=65535 && /^[A-Za-z_][\w.-]{0,63}$/.test(target),'Invalid Tcl endpoint');
        this.target=target;
        this.socket=net.createConnection({host,port});
        this.socket.setNoDelay(true);
        this.socket.on('error',e=>this.close(e));
        this.socket.on('close',()=>this.close(Error('OpenOCD Tcl disconnected')));
        this.socket.on('data',data=>{
            const request=this.pending;
            if(!request) return this.close(Error('Unexpected Tcl frame'));
            request.buffer=Buffer.concat([request.buffer,data]);
            if(request.buffer.length>request.words*16+128) return this.close(Error('Oversized Tcl response'));
            const end=request.buffer.indexOf(26);
            if(end<0) return;
            if(end!==request.buffer.length-1) return this.close(Error('Unexpected trailing Tcl frame'));
            const values=request.buffer.toString('ascii',0,end).trim().split(/\s+/);
            if(values.length!==request.words || values.some(x=>!(/^(?:0x[\da-f]{1,8}|\d{1,10})$/i.test(x)) || Number(x)>0xffffffff))
                return this.close(Error('Invalid OpenOCD read_memory response'));
            clearTimeout(request.timer);
            this.pending=null;
            const b=Buffer.alloc(values.length*4);
            values.forEach((v,i)=>b.writeUInt32LE(Number(v),4*i));
            request.resolve(b);
        });
    }
    close(error=Error('Tcl connection closed')) {
        this.closed=true;
        if(this.pending) { clearTimeout(this.pending.timer); this.pending.reject(error); this.pending=null; }
        this.socket.destroy();
    }
    read(address,size,deadline) {
        check(!this.closed && !this.pending,'Tcl connection unavailable');
        check(address%4===0 && size%4===0 && size<=512 && (inRam(address,size)||inRom(address,size)),'Invalid aligned memory read');
        const ms=deadline-performance.now();
        check(ms>0,'RTDV transaction timed out');
        return new Promise((resolve,reject)=>{
            const words=size/4;
            this.pending={resolve,reject,words,buffer:Buffer.alloc(0),
                timer:setTimeout(()=>this.close(Error('OpenOCD Tcl timeout')),ms)};
            this.socket.write(this.target+' read_memory '+hex(address)+' 32 '+words+'\x1a');
        });
    }
}

class Contention extends Error {}
function stable(ok,reason) { if(!ok) throw new Contention(reason); }
class Transaction {
    constructor(reader,d,ms=250) { this.reader=reader; this.d=d; this.deadline=performance.now()+ms; }
    read(a,n) {return this.reader.read(a,n,this.deadline);}
    async word(a) { return u32(await this.read(a,4),0); }
    async lifecycle() {
        const a=this.d.ctl, guard=await this.word(a);
        stable(!(guard&1),'Lifecycle publication in progress');
        const p=await this.read(a,32);
        stable(guard===await this.word(a) && u32(p,0)===guard,'Boot changed during read');
        check(u32(p,4)===1,'RTDV lifecycle '+(['INITIALIZING','READY','FAULT','DISABLED'][u32(p,4)]||'unknown'));
        return {guard,boot:u64(p,8).toString(),flags:u32(p,16)};
    }
    async consistent(fn) {
        const before=await this.lifecycle(), result=await fn(before), after=await this.lifecycle();
        stable(before.guard===after.guard && before.boot===after.boot,'Lifecycle changed during transaction');
        stable(performance.now()<=this.deadline,'Transaction exceeded time budget');
        return result;
    }
    snapshot() {
        return this.consistent(async life=>{
            const {snap,tasks}=this.d, g=await this.word(snap);
            stable(!(g&1),'Snapshot publication in progress');
            const h=await this.read(snap,64), n=u32(h,44);
            stable(g===u32(h,0) && n<=tasks && u32(h,4)===64+n*96 && u64(h,8).toString()===life.boot &&
                u64(h,16)>0n && (u32(h,48)&1),'Snapshot unavailable');
            const chunks=[];
            for(let off=0;off<n*96;off+=512) chunks.push(await this.read(snap+64+off,Math.min(512,n*96-off)));
            stable(await this.word(snap)===g,'Snapshot changed during read');
            const b=Buffer.concat(chunks), rows=[];
            for(let i=0;i<n;i++) {
                const p=i*96, name=b.subarray(p+64,p+88), nul=name.indexOf(0);
                check(nul>=0,'Unterminated task name');
                rows.push({id:u32(b,p),state:b.readUInt16LE(p+4),wait_kind:b.readUInt16LE(p+6),
                    base_priority:b.readUInt16LE(p+8),priority:b.readUInt16LE(p+10),flags:u32(b,p+12),
                    wait:u32(b,p+16),stack_base:hex(u32(b,p+20)),stack_bytes:u32(b,p+24),stack_peak:u32(b,p+28),
                    time:u64(b,p+32).toString(),switches:u64(b,p+40).toString(),since:u64(b,p+48).toString(),
                    deadline:u64(b,p+56).toString(),name:new TextDecoder('utf-8',{fatal:true}).decode(name.subarray(0,nul)),
                    result:u32(b,p+88)});
            }
            check(rows.every(t=>t.id && t.state<=2) && new Set(rows.map(t=>t.id)).size===n,'Invalid task table');
            const current=u32(h,40);
            check(!current || rows.some(t=>t.id===current),'Unknown assigned context');
            return {...life,no:u64(h,16).toString(),ticks:u64(h,24).toString(),watermark:u64(h,32).toString(),
                current:u32(h,40),valid:u32(h,48),tasks:rows};
        });
    }
    async slot(index) {
        const a=this.d.events+index*40, g=await this.word(a);
        stable(!(g&1),'Event slot is being published');
        const b=await this.read(a,40);
        stable(await this.word(a)===g && u32(b,0)===g,'Event overwritten during read');
        return {type:b.readUInt16LE(4),flags:b.readUInt16LE(6),seq:u64(b,8).toString(),ticks:u64(b,16).toString(),
            a:u32(b,24),b:u32(b,28),c:u32(b,32)};
    }
    events(boot,next,limit=32) {
        return this.consistent(async life=>{
            const d=this.d;
            if(life.boot!==boot || !(life.flags&2)) return {gap:'Boot changed or trace invalid'};
            if(!await this.word(d.ctl+36)) return {events:[]};
            const low=await this.word(d.ctl+32), mask=d.capacity-1;
            const last=await this.slot((low-1)&mask), head=BigInt(last.seq);
            stable(head>0n && Number(head&0xffffffffn)===low,'Head overwritten during read');
            const oldest=head>=BigInt(d.capacity)?head-BigInt(d.capacity)+1n:1n;
            if(next<oldest) return {gap:'Ring overrun',from:next.toString(),to:(oldest-1n).toString()};
            const events=[];
            // Smaller contiguous groups leave the wire available for GDB between reads.
            while(next<=head && events.length<limit) {
                const index=Number((next-1n)&BigInt(mask));
                const n=Math.min(12,d.capacity-index,limit-events.length,Number(head-next+1n));
                const a=d.events+40*index, initial=await this.read(a,n*40);
                const payload=await this.read(a,n*40), final=await this.read(a,n*40);
                for(let i=0;i<n;i++,next++) {
                    const p=i*40, g=u32(initial,p);
                    stable(!(g&1) && g===u32(final,p) && g===u32(payload,p) && u64(payload,p+8)===next,'Event slot changed');
                    events.push({seq:next.toString(),ticks:u64(payload,p+16).toString(),type:payload.readUInt16LE(p+4),
                        flags:payload.readUInt16LE(p+6),a:u32(payload,p+24),b:u32(payload,p+28),c:u32(payload,p+32)});
                }
            }
            return {events};
        });
    }
}
module.exports={elfDescriptor,descriptor,TclReader,Transaction,Contention,hex};
