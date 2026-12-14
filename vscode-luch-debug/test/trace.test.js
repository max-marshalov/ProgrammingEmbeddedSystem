'use strict';
const test=require('node:test');
const assert=require('node:assert/strict');
const {ItmDecoder}=require('../client/traceDecoder');
const net=require('node:net');
const {once}=require('node:events');
const {traceUi}=require('../client/trace');

test('Trace view captures RTT from loopback through Connect Trace',async()=>{
    const server=net.createServer(socket=>{
        const bytes=Buffer.from('Счётчик 15\nпоследняя строка');
        socket.write(bytes.subarray(0,1));socket.end(bytes.subarray(1));
    });
    server.listen(0,'127.0.0.1');await once(server,'listening');
    let provider;
    const api={EventEmitter:class {fire(){}},TreeItem:class {constructor(label){this.label=label;}},
        window:{registerTreeDataProvider(id,p){provider=p;},showQuickPick:async list=>list[0],
            showInputBox:async()=>String(server.address().port)},
        debug:{onDidTerminateDebugSession(){},onDidChangeActiveDebugSession(){}}};
    const session={id:'trace-test',configuration:{server:{kind:'qemu'}}};
    api.debug.activeDebugSession=session;
    const commands={}, context={subscriptions:[]};
    try {
        traceUi(context,(k,fn)=>commands[k]=fn,()=>session,api);
        await commands.startTrace();
        const deadline=Date.now()+2000;
        while(!provider.getChildren()[0]?.label.includes('Disconnected') && Date.now()<deadline)
            await new Promise(resolve=>setTimeout(resolve,10));
        const lines=provider.getChildren().map(row=>row.label);
        assert.equal(lines.length,3,`Expected a status and two RTT rows: ${lines}`);
        assert.match(lines[0],/Disconnected/);
        assert.match(lines[1],/Счётчик 15$/);
        assert.match(lines[2],/последняя строка$/);
    } finally {
        for(const entry of context.subscriptions) entry?.dispose?.();
        await new Promise(resolve=>server.close(resolve));
    }
});

test('decodes fragmented SWO, filters ITM ports and resynchronizes after loss',()=>{
    const decoder=new ItmDecoder(2), rows=[];
    const sync=[0,0,0,0,0,128];
    for (const byte of [99,...sync,0x11,42,0x01,65,0x13,0x78,0x56,0x34,0x12,0x70,0x04,0x11,23,...sync,0x11,7])
        decoder.push(Buffer.from([byte]),s=>rows.push(s));
    assert.deepEqual(rows,['ITM synchronized','ITM 2 · 42','ITM 2 · 305419896','ITM overflow · samples lost',
        'Unsupported ITM header · waiting for sync','ITM synchronized','ITM 2 · 7']);
});
