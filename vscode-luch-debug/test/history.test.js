'use strict';
const {test}=require('node:test');
const assert=require('node:assert/strict');
const {History,plotSample}=require('../client/history');
const batch=(time,value='2')=>({monotonicMs:time,state:'RUNNING',rows:[{expression:'counter',value,quality:'RUNNING'}]});
test('retains the configured time window and sequence order across ring wraps',()=>{
    const history=new History(1,1e6,3);
    for(const t of [0,500,700,1100,1150]) history.append(batch(t));
    assert.deepEqual(history.since().map(e=>e.seq),[3,4,5]);
    assert.deepEqual(history.since(3).map(e=>e.seq),[4,5]);
    history.append(batch(3000));
    assert.equal(history.firstSeq,6);
    history.clear();
    history.append(batch(3100));
    assert.equal(history.since()[0].seq,7);
    assert.ok(history.since()[0].gap);
});
test('enforces total budget, records an explicit gap and keeps exact scalar strings for CSV',()=>{
    const history=new History(60,2000,100);
    history.append(batch(10,'18446744073709551615'));
    assert.equal(history.since()[0].batch.rows[0].value,'18446744073709551615');
    history.append(batch(20,'9'.repeat(3000)));
    history.append(batch(30));
    assert.equal(history.sequence,2);
    assert.ok(history.since(1)[0].gap);
    for(let i=40;i<1000;i+=10) history.append(batch(i));
    assert.ok(history.bytes<=2000 && history.length<4);
});
test('plots only finite available values and preserves failed samples as gaps',()=>{
    const b=batch(4);
    b.rows.push({expression:'missing',quality:'unavailable'},{expression:'bad',value:'NaN',quality:'HALTED'});
    const values=plotSample({seq:1,batch:b,gap:true});
    assert.deepEqual(Object.keys(values.values),['counter']);
    assert.equal(values.time,4);assert.equal(values.values.counter,2);assert.ok(values.gap);
});
