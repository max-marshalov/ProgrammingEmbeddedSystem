// Read the running Discovery through an existing OpenOCD Tcl port.
// node examples/luch-rtos/tests/viewer-discovery.cjs PORT [recording.jsonl]
'use strict';
const assert = require('node:assert/strict');
const path = require('node:path');
const fs = require('node:fs/promises');
const {setTimeout: delay} = require('node:timers/promises');
const {elfDescriptor, TclReader, Transaction, Contention} = require('../../../vscode-luch-debug/client/rtos-wire');
const {Timeline, replay} = require('../../../vscode-luch-debug/client/rtos-model');

async function verify(port, recording) {
    const image = await elfDescriptor(path.join(__dirname, '../build/f4discovery/viewer/rtos.elf'));
    const reader = new TclReader(port, 'stm32f4x.cpu');
    const model = new Timeline(), log = [];
    function accept(record) {
        model.apply(record);
        log.push(JSON.stringify(record));
    }
    let firstTick;
    try {
        assert.deepEqual(await reader.read(image.addr, image.bytes.length, performance.now()+1000), image.bytes);
        const transaction = () => new Transaction(reader, image.descriptor);
        // Fill one complete 30 s dashboard window, including both load phases.
        const deadline = performance.now()+31000;
        while (performance.now()<deadline) {
            try {
                const s = await transaction().snapshot();
                if (!model.snapshot) {
                    firstTick=BigInt(s.ticks);
                    accept({type:'session', format_version:1, boot:s.boot, descriptor:image.descriptor});
                    accept({type:'snapshot', baseline:true, data:s});
                } else {
                    const batch = await transaction().events(model.boot, model.next);
                    if(batch.gap) {
                        accept({type:'gap',reason:batch.gap,from:batch.from,to:batch.to});
                        accept({type:'snapshot',baseline:true,data:s});
                        await delay(50);
                        continue;
                    }
                    if (batch.events.length) accept({type:'events', boot:s.boot, events:batch.events});
                    if (model.snapshot.no!==s.no) accept({type:'snapshot', data:s});
                }
            } catch (error) {
                if (!(error instanceof Contention)) throw error;
            }
            await delay(50);
        }
    } finally { reader.close(); }
    assert.deepEqual(model.snapshot?.tasks.map(t=>t.name),
        ['Idle','Sampler','Worker','SignalRx','SignalTx','TimeoutProbe','Background','FaultControl']);
    assert.ok(BigInt(model.snapshot.ticks)-firstTick>=30n*BigInt(image.descriptor.hz),'short capture');
    const samples = model.intervals.filter(p=>p.load!=null);
    assert.ok(samples.length>=20 && samples.every(p=>Number.isFinite(p.rate) && p.rate>0));
    assert.ok(samples.filter(p=>p.load<25 && p.shares[3]<15).length>=4, 'missing low load phase');
    assert.ok(samples.filter(p=>p.load>50 && p.shares[3]>40).length>=4, 'missing high load phase');
    const switches=model.rows.filter(e=>e.type===1);
    const assignments=model.snapshot.tasks.map(t=>switches.filter(e=>e.b===t.id).length);
    assert.ok(assignments.every(n=>n>=2), 'missing repeated assignment to a task: '+assignments);
    assert.ok(model.rows.some(e=>e.type===4 && e.a===4 && e.b===1 && e.c===1), 'no SignalRx semaphore wakeup');
    assert.ok(model.rows.some(e=>e.type===4 && e.a===6 && e.b===2 && e.c===2), 'no TimeoutProbe semaphore timeout');
    if (recording) {
        await fs.writeFile(recording, log.join('\n')+'\n');
        const played = new Timeline();
        await replay(recording, r=>played.apply(r));
        assert.deepEqual(played.view(), model.view());
    }
    const range = values => [Math.min(...values),Math.max(...values)].map(n=>Number(n.toFixed(2)));
    console.log(JSON.stringify({samples:samples.length, events:model.rows.length,assignments,
        loadPercent:range(samples.map(p=>p.load)), workerPercent:range(samples.map(p=>p.shares[3])),
        assignmentsPerSecond:range(samples.map(p=>p.rate))}));
}
verify(Number(process.argv[2]),process.argv[3]).catch(e=>{console.error(e);process.exitCode=1;});
