'use strict';

// Unformatted ITM input. After an unsupported header, wait for a sync packet
// so that payload bytes cannot be mistaken for stimulus headers.
class ItmDecoder {
    constructor(port) {
        this.port=port;
        this.pending=Buffer.alloc(0);
        this.synced=false;
    }
    push(chunk, emit) {
        const data=Buffer.concat([this.pending,chunk]);
        const sync=Buffer.from([0,0,0,0,0,0x80]);
        let i=0;
        while(i<data.length) {
            if(!this.synced) {
                const start=data.indexOf(sync,i);
                if(start<0) { i=Math.max(i,data.length-5);break; }
                i=start+sync.length;
                this.synced=true;
                emit('ITM synchronized');
                continue;
            }
            const header=data[i], code=header&3;
            if(code) {
                const bytes=code===3?4:code;
                if(i+1+bytes>data.length) break;
                const port=header>>>3;
                if(header&4) emit('DWT '+port+' · 0x'+data.readUIntLE(i+1,bytes).toString(16));
                else if(this.port===undefined || this.port===port) emit('ITM '+port+' · '+data.readUIntLE(i+1,bytes));
                i+=bytes+1;
            } else if(header===0x70) {emit('ITM overflow · samples lost');i++;}
            else if(header===0) {this.synced=false;}
            else if((header&15)===0 || header===0x94 || header===0xb4) {
                let end=i+1;
                if(header&128) {
                    while(end<data.length && end-i<=5 && (data[end]&128)) end++;
                    if(end-i>5) {this.synced=false;emit('Invalid timestamp · waiting for sync');i++;continue;}
                    if(end===data.length) break;
                    end++;
                }
                i=end;
            } else {this.synced=false;emit('Unsupported ITM header · waiting for sync');i++;}
        }
        this.pending=Buffer.from(data.subarray(i));
    }
}
module.exports={ItmDecoder};
