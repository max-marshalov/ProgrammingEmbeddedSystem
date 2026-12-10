'use strict';

// The history can be constrained by time, number of batches or storage usage.
// Keep a single copy shared by table, CSV and every plot in the session.
class History {
    constructor(seconds=60, maxBytes=16*1024*1024, capacity=10000) {
        this.windowMs=seconds*1000;
        this.maxBytes=maxBytes;
        this.entries=new Array(capacity);
        this.sequence=0;
        this.clear();
    }
    clear() {
        this.entries.fill(undefined);
        this.head=0;
        this.length=0;
        this.bytes=0;
        this.gap=true;
    }
    markGap() { this.gap=true; }
    append(batch) {
        const bytes=2*Buffer.byteLength(JSON.stringify(batch))+256+batch.rows.length*192;
        if(bytes>this.maxBytes) {this.markGap();return;}
        while(this.length && (this.length===this.entries.length || this.bytes+bytes>this.maxBytes ||
            batch.monotonicMs-this.entries[this.head].batch.monotonicMs>this.windowMs)) {
            this.bytes-=this.entries[this.head].bytes;
            this.entries[this.head]=undefined;
            this.head=(this.head+1)%this.entries.length;
            this.length--;
        }
        const index=(this.head+this.length)%this.entries.length;
        this.entries[index]={seq:++this.sequence, gap:this.gap, batch, bytes};
        this.gap=false;
        this.length++; this.bytes+=bytes;
    }
    get firstSeq() { return this.length ? this.entries[this.head].seq : this.sequence+1; }
    since(sequence=0) {
        const offset=Math.max(0,sequence-this.firstSeq+1);
        const result=[];
        for(let i=offset;i<this.length;i++) result.push(this.entries[(this.head+i)%this.entries.length]);
        return result;
    }
}

function plotSample(entry) {
    const {batch,gap}=entry;
    const values=Object.create(null);
    for(const row of batch.rows) {
        if(row.quality!=='RUNNING' && row.quality!=='HALTED') continue;
        const n=Number(row.value);
        if(Number.isFinite(n)) values[row.expression]=n;
    }
    return {seq:entry.seq, time:batch.monotonicMs, state:batch.state, gap, values};
}
module.exports={History,plotSample};
