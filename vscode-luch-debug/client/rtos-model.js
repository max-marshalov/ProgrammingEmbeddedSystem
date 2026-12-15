'use strict';
const {createWriteStream,createReadStream} = require('node:fs');
const {finished} = require('node:stream/promises');

const HISTORY_LIMIT=4096, WINDOW_SECONDS=30n;
const MAX_CHART_INTERVALS=512;
function shares(prev,s) {
    const result={};
    if(!prev || s.boot!==prev.boot || !(s.flags&prev.flags&1) || !(s.valid&prev.valid&2) ||
        !s.current || !prev.current || BigInt(s.no)<=BigInt(prev.no)) return result;
    const dt=BigInt(s.ticks)-BigInt(prev.ticks);
    if(dt<=0n) return result;
    for(const t of s.tasks) {
        const old=prev.tasks.find(x=>x.id===t.id);
        if(!old || !(t.flags&old.flags&8)) continue;
        const delta=BigInt(t.time)-BigInt(old.time);
        if(delta>=0n && delta<=dt) result[t.id]=Number((delta*10000n+dt/2n)/dt)/100;
    }
    return result;
}

class Timeline {
    constructor() {
        this.rows=[]; this.spans=[]; this.marks=[]; this.open=new Map();
        this.intervals=[];
        this.metrics={}; this.counts={missed:'0',unavailable:0,errors:0,resync:0};
    }
    mark(reason) {
        this.marks.push({ticks:this.through,reason});
        if(this.marks.length>128) this.marks.shift();
    }
    boundary(reason,clockBreak=true) {
        for(const [key,span] of this.open) this.finish(key,span,this.through);
        this.open.clear(); this.next=undefined;
        if(clockBreak) {this.previous=null;this.metrics={};}
        this.mark(reason);
    }
    finish(key,span,ticks) {
        if(ticks && BigInt(ticks)>BigInt(span.start)) this.spans.push({...span,end:ticks});
        this.open.delete(key);
        if(this.spans.length>HISTORY_LIMIT) this.spans.splice(0,this.spans.length-HISTORY_LIMIT);
    }
    lane(id,kind,value,ticks) {
        const key=kind+id, old=this.open.get(key);
        if(old) this.finish(key,old,ticks);
        if(id && value) this.open.set(key,{id,kind,value,start:ticks});
    }
    sample(s) {
        const prev=this.previous;
        this.metrics=shares(prev,s);
        this.previous=s;
        if(!prev || BigInt(s.ticks)<=BigInt(prev.ticks) || BigInt(s.no)<=BigInt(prev.no)) return;
        const idle=s.tasks.filter(t=>t.flags&32);
        const idleShare=idle.length===1 && prev.tasks.some(t=>t.id===idle[0].id && (t.flags&32))
            ? this.metrics[idle[0].id] : undefined;
        let assignments=0n;
        const complete=s.tasks.length===prev.tasks.length && s.tasks.every(t=>{
            const old=prev.tasks.find(p=>p.id===t.id);
            if(this.metrics[t.id]==null || !old || BigInt(t.switches)<BigInt(old.switches)) return false;
            assignments+=BigInt(t.switches)-BigInt(old.switches);
            return true;
        });
        const rate=complete && this.hz ? Number(assignments)*this.hz/Number(BigInt(s.ticks)-BigInt(prev.ticks)) : null;
        this.intervals.push({start:prev.ticks,end:s.ticks,shares:this.metrics,
            load:idleShare==null?null:Math.round((100-idleShare)*100)/100,rate});
        const cutoff=BigInt(s.ticks)-BigInt(this.hz)*WINDOW_SECONDS;
        while(this.intervals.length>MAX_CHART_INTERVALS || BigInt(this.intervals[0].end)<cutoff) this.intervals.shift();
    }
    apply(r) {
        if(r.type==='session') {
            this.boundary(r.reason||'Session');
            if(r.descriptor) {
                if(this.boot!==r.boot || this.build!==r.descriptor.build) {
                    this.spans=[];this.rows=[];this.marks=[];this.through=undefined;this.snapshot=null;
                    this.intervals=[];
                }
                this.boot=r.boot;this.build=r.descriptor.build;this.hz=r.descriptor.hz;
            }
        } else if(r.type==='gap'||r.type==='diagnostic') {
            this.boundary(r.reason,r.type==='diagnostic');
            if(r.from && r.to) this.counts.missed=(BigInt(this.counts.missed)+BigInt(r.to)-BigInt(r.from)+1n).toString();
            if(r.type==='diagnostic') this.counts.errors++;
            else if(!r.from) this.counts.unavailable++;
        } else if(r.type==='snapshot') {
            const s=r.data;
            if(this.boot!==s.boot) throw Error('Snapshot belongs to another boot');
            if(this.previous?.no!==s.no) {
                this.sample(s);
            }
            this.snapshot=s;
            if(r.baseline) {
                this.boundary('Snapshot baseline',false);this.counts.resync++;
                this.through=s.ticks; this.next=BigInt(s.watermark)+1n;
                this.current=s.current; this.lane(s.current,'context','Running',s.ticks);
                for(const t of s.tasks) this.lane(t.id,'state',t.state===2?'Waiting':t.state===1?'Ready':'Inactive',s.ticks);
            } else if(this.next===BigInt(s.watermark)+1n && BigInt(s.ticks)>=BigInt(this.through)) this.through=s.ticks;
        } else if(r.type==='events') {
            if(this.next===undefined || r.boot!==this.boot) throw Error('Events without matching baseline');
            // Validate the entire batch before committing any interval to the model.
            let seq=this.next, time=BigInt(this.through), current=this.current;
            const ids=new Set(this.snapshot.tasks.map(t=>t.id));
            for(const e of r.events) {
                if(BigInt(e.seq)!==seq++ || BigInt(e.ticks)<time || e.flags!==0 || ![1,2,3,4].includes(e.type))
                    throw Error('Discontinuous or unsupported event');
                if(e.type===1) {
                    if(e.a!==current || e.a===e.b || !ids.has(e.b) || e.c!==0) throw Error('Inconsistent context switch');
                    current=e.b;
                } else if(!ids.has(e.a) || e.type===2 && ((e.b&65535)>2 || (e.b>>>16)>7) ||
                    e.type===4 && (e.b<1 || e.b>4)) throw Error('Invalid task event');
                time=BigInt(e.ticks);
            }
            for(const e of r.events) {
                if(e.type===1) {
                    this.lane(e.a,'context',null,e.ticks);this.lane(e.b,'context','Running',e.ticks);
                    this.current=e.b;
                } else if(e.type===2) this.lane(e.a,'state',(e.b&65535)===2?'Waiting':(e.b&65535)===1?'Ready':'Inactive',e.ticks);
                this.rows.push(e);this.through=e.ticks;
            }
            this.next=seq;
        }
        if(this.hz && this.through) {
            const cutoff=BigInt(this.through)-BigInt(this.hz)*WINDOW_SECONDS;
            while(this.rows.length && (this.rows.length>HISTORY_LIMIT || BigInt(this.rows[0].ticks)<cutoff)) this.rows.shift();
            while(this.spans.length && BigInt(this.spans[0].end)<cutoff) this.spans.shift();
        }
    }
    view() {
        return {snapshot:this.snapshot,metrics:this.metrics,intervals:this.intervals,events:this.rows,marks:this.marks,
            through:this.through,hz:this.hz,counts:this.counts,
            spans:[...this.spans,...Array.from(this.open.values(),s=>({...s,end:this.through}))]};
    }
}

class Recorder {
    constructor(path,onError) {
        this.stream=createWriteStream(path,{flags:'w',encoding:'utf8'});
        this.onError=onError;this.pending=true;this.closed=false;
        this.stream.on('error',e=>this.fail(e));
    }
    fail(e) {
        if(!this.closed) { this.closed=true;this.stream.destroy();this.onError('Incomplete recording: '+e.message); }
    }
    write(r) {
        if(this.closed) return;
        const line=JSON.stringify(r)+'\n';
        if(this.stream.writableLength+Buffer.byteLength(line)>1024*1024) return this.fail(Error('disk queue full'));
        this.stream.write(line);
    }
    async close() {
        if(this.closed) return;
        this.stream.end();
        try { await finished(this.stream); this.closed=true; } catch(e) {this.fail(e);}
    }
}
async function* records(path) {
    let tail='',first=true, needsBaseline=true;
    for await(const chunk of createReadStream(path,{encoding:'utf8'})) {
        const lines=(tail+chunk).split('\n');tail=lines.pop();
        if(tail.length>1024*1024) throw Error('Oversized recording line');
        for(const line of lines) {
            if(line.length>1024*1024) throw Error('Oversized recording line');
            if(!line.trim()) continue;
            const r=JSON.parse(line);
            if(first && (r.format_version!==1 || r.type!=='session'||!r.descriptor)) throw Error('Invalid RTDV recording header');
            if(!['session','snapshot','events','gap','diagnostic'].includes(r.type)) throw Error('Unknown recording entry');
            if(r.type==='session' && r.descriptor) {
                if(!needsBaseline || first) needsBaseline=true;
                else throw Error('Recording segment missing its snapshot baseline');
            } else if(needsBaseline) {
                if(r.type!=='snapshot' || !r.baseline) throw Error('Missing recording baseline');
                needsBaseline=false;
            }
            first=false;yield r;
        }
    }
    if(first || needsBaseline) throw Error('Recording has no baseline');
    return tail ? 'Incomplete recording: discarded the unterminated final line.' : '';
}
async function replay(path,onRecord) {
    const stream=records(path);
    try {
        while(true) {const r=await stream.next();if(r.done)return r.value;onRecord(r.value);}
    } finally {await stream.return();}
}
module.exports={Timeline,Recorder,records,replay,shares};
