'use strict';
const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs/promises'),os=require('node:os'),path=require('node:path');
const {once}=require('node:events');
const {validate,preflight,endpoint}=require('../client/preflight');
const {findCubeOpenOcd,openOcdExecutable}=require('../client/openocd');
const profile=()=>({type:'luch',request:'attach',name:'test',program:'demo.elf',haltOnAttach:true,
    server:{kind:'qemu',mode:'external',gdbAddress:'127.0.0.1:3334'}});
test('finds the newest installed CubeIDE OpenOCD and preserves explicit paths',async t=>{
    const root=await fs.mkdtemp(path.join(os.tmpdir(),'luch-cube-'));
    t.after(()=>fs.rm(root,{recursive:true,force:true}));
    const binary=version=>path.join(root,'STM32CubeIDE_'+version,'STM32CubeIDE','plugins',
        'com.st.stm32cube.ide.mcu.externaltools.openocd.win32_1','tools','bin','openocd.exe');
    for(const version of ['1.8','1.18']) {
        await fs.mkdir(path.dirname(binary(version)),{recursive:true});
        await fs.writeFile(binary(version),'');
    }
    assert.equal(await findCubeOpenOcd(root),binary('1.18'));
    assert.equal(await openOcdExecutable(binary('1.8'),root),binary('1.8'));
    assert.equal(await openOcdExecutable('./my-openocd',root),path.join(root,'my-openocd'));
});
test('rejects invalid policies and addresses before opening any tool',()=>{
    for(const change of [{haltOnAttach:false},{flashOnLaunch:true},{resetMode:'system'},{live:{historySeconds:0}},
        {live:{maxReadRequestsPerCycle:1000}},{server:{kind:'qemu',mode:'managed'}}]) assert.throws(()=>validate({...profile(),...change}));
    assert.throws(()=>endpoint('127.0.0.1:65536'));
    assert.deepEqual(endpoint('[::1]:3334'),{host:'::1',port:3334});
    assert.doesNotThrow(()=>validate(profile()));
});
test('validates ARM ELF then checks versions and opens only a TCP handshake',async t=>{
    const dir=await fs.mkdtemp(path.join(os.tmpdir(),'luch-preflight-'));
    const file=path.join(dir,'demo.elf');
    t.after(async()=>{await fs.unlink(file);await fs.rmdir(dir);});
    const config={...profile(),gdbPath:process.execPath};
    await fs.writeFile(file,Buffer.alloc(52));
    await assert.rejects(preflight(config,dir,process.execPath),/ARM ELF/);
    const header=Buffer.alloc(52);
    header.writeUInt32BE(0x7f454c46);header[4]=1;header[5]=1;header.writeUInt16LE(40,18);
    await fs.writeFile(file,header);
    let bytes=0;
    const server=require('node:net').createServer(socket=>socket.on('data',data=>{bytes+=data.length;}));
    server.listen(0,'127.0.0.1');await once(server,'listening');
    try {
        config.server.gdbAddress='127.0.0.1:'+server.address().port;
        // The JVM uses -version; use an actual Java installation here.
        const details=await preflight(config,dir,'java');
        assert.equal(details.length,4);assert.match(details[3],/TCP reachable/);
    } finally {await new Promise(resolve=>server.close(resolve));}
    assert.equal(bytes,0);
});
