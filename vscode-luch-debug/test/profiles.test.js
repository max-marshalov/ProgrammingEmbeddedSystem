'use strict';
const { test }=require('node:test');
const assert=require('node:assert/strict');
const {read,change}=require('../client/jsonc');
test('the standard F4 launch opens the running SRAM transport',()=>{
    const text=require('node:fs').readFileSync(require('node:path').join(__dirname,'../../.vscode/launch.json'),'utf8');
    const profile=read(text).find(p=>p.name==='Luch · F4 Discovery (ST-Link)');
    assert.equal(profile.type,'luch');
    assert.equal(profile.device,'STM32F407VG');
    assert.equal(profile.server.kind,'openocd');
    assert.equal(profile.server.mode,'managed');
    assert.equal(profile.live.transport,'openocd-tcl');
});
const initial='{\r\n  "version": "0.2.0",\r\n  "configurations": [\r\n    // legacy profile\r\n    {"name":"existing","type":"cppdbg"},\r\n    {"name":"local","type":"luch","request":"launch","program":"\${workspaceFolder}/file.elf",\r\n      "server":{"mode":"managed", /* leave me */ "vendorField":17},},\r\n  ]\r\n}';
test('edits a single nested property without losing JSONC, variables or vendor fields',()=>{
    const before=read(initial)[1];
    const next=change(initial,1,before,{...before,server:{...before.server,mode:'external'}});
    assert.equal(next,initial.replace('"managed"','"external"'));
});
test('clone, delete, reject stale saves and name collisions',()=>{
    const original=read(initial)[1], clone={...original,name:'copy'};
    const added=change(initial,undefined,undefined,clone);
    assert.deepEqual(read(added),[...read(initial),clone]);
    assert.deepEqual(read(change(added,2,clone,undefined)),read(initial));
    assert.throws(()=>change(initial,0,clone,original),/changed/);
    assert.throws(()=>change(initial,0,undefined,original),/unique/);
    assert.throws(()=>read('{invalid'),/Invalid/);
});
test('preserves comments and trailing commas in nested arrays',()=>{
    const text=initial.replace('"vendorField":17','"configFiles":["board.cfg", /* board overlay */ "clock.cfg",]');
    const original=read(text)[1];
    const edited={...original,server:{...original.server,configFiles:['board.cfg','low-speed.cfg']}};
    assert.equal(change(text,1,original,edited),text.replace('"clock.cfg"','"low-speed.cfg"'));
});
