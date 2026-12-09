'use strict';
const fs=require('node:fs/promises');
const net=require('node:net');
const path=require('node:path');
const {openOcdExecutable}=require('./openocd');
const {promisify}=require('node:util');
const execFile=promisify(require('node:child_process').execFile);

function endpoint(text) {
    const match=/^([a-z0-9][a-z0-9.-]*|\[[\da-f:]+\]):(\d{1,5})$/i.exec(text||'');
    if(!match || Number(match[2])<1 || Number(match[2])>65535) throw Error('Expected GDB host:port.');
    return {host:match[1].replace(/^\[|\]$/g,''),port:Number(match[2])};
}
function validate(cfg) {
    if(cfg.type!=='luch' || !['attach','launch'].includes(cfg.request) || typeof cfg.name!=='string' || !cfg.name.trim()) throw Error('Choose a Luch launch or attach profile and enter a name.');
    if(typeof cfg.program!=='string' || !cfg.program.trim()) throw Error('Set the program ELF.');
    const server=cfg.server;
    if(!['openocd','qemu'].includes(server?.kind) || !['managed','external'].includes(server?.mode)) throw Error('Choose a supported server and ownership mode.');
    if(server.mode==='external' && !/\$\{[^}]+}/.test(server.gdbAddress||'')) endpoint(server.gdbAddress);
    if(server.kind==='openocd' && server.mode==='managed' &&
        (!Array.isArray(server.configFiles)||!server.configFiles.length||server.configFiles.some(f=>typeof f!=='string'||!f.trim()))) throw Error('Select an OpenOCD configuration file.');
    if(cfg.request==='attach' && (server.mode!=='external' || cfg.haltOnAttach!==true || cfg.flashOnLaunch || cfg.verifyFlash || cfg.resetMode || cfg.runToEntryPoint)) throw Error('Attach needs an external server and permission to halt. Remove flash, verification, reset and entry options.');
    if(server.kind==='qemu' && (cfg.flashOnLaunch || cfg.resetMode)) throw Error('QEMU loads the binary image at startup. Remove flash and reset options.');
    if(cfg.resetMode!==undefined && cfg.resetMode!=='system') throw Error('Unsupported reset mode.');
    if(cfg.live?.allowWrites) throw Error('Live writes are unsupported.');
    if(cfg.live?.transport==='openocd-tcl' && (server.kind!=='openocd' || server.mode!=='managed' || cfg.device!=='STM32F407VG'))
        throw Error('OpenOCD Tcl sampling requires managed OpenOCD and device STM32F407VG.');
    for(const [key,value,min,max] of [
        ['GDB port',server.gdbPort,1,65535],['Startup timeout',server.startupTimeoutMs,100,60000],
        ['Live interval',cfg.live?.intervalMs,100,5000],['History seconds',cfg.live?.historySeconds,1,3600],
        ['Live byte budget',cfg.live?.maxBytesPerCycle,1,4096],['Live read budget',cfg.live?.maxReadRequestsPerCycle,1,64]]) {
        if(value!==undefined && (!Number.isInteger(value)||value<min||value>max)) throw Error(key+' must be an integer from '+min+' to '+max+'.');
    }
}
async function tcp(address) {
    await new Promise((resolve,reject)=>{
        const socket=net.createConnection(endpoint(address));
        const done=e=>{socket.destroy();e?reject(e):resolve();};
        socket.setTimeout(1500,()=>done(Error('TCP connection timed out.')));
        socket.once('error',done);
        socket.once('connect',()=>done());
    });
}
async function preflight(cfg,folder,java) {
    validate(cfg);
    const expand=text=>{
        const result=text.replaceAll('${workspaceFolder}',folder).replace(/\$\{env:([^}]+)}/g,(token,key)=>process.env[key]??token);
        if(/\$\{[^}]+}/.test(result)) throw Error('VS Code resolves this variable when starting the session: '+text);
        return result;
    };
    const cwd=path.resolve(folder,expand(cfg.cwd||'.')), file=name=>path.resolve(cwd,expand(name));
    const elf=await fs.open(file(cfg.program),'r');
    try {
        const data=Buffer.alloc(52);
        const {bytesRead}=await elf.read(data);
        if(bytesRead<52 || data.readUInt32BE()!==0x7f454c46 || data[4]!==1 || data[5]!==1 || data.readUInt16LE(18)!==40)
            throw Error('Expected a 32-bit little-endian ARM ELF.');
    } finally {await elf.close();}
    const server=cfg.server, details=['ARM ELF · '+file(cfg.program)];
    const tools=[[java,'-version'],[cfg.gdbPath||process.env.LUCH_GDB||'gdb-multiarch','--version']];
    if(server.mode==='managed') {
        if(server.kind==='openocd') {
            for(const name of server.configFiles) {
                if (!/^(interface|target|board)\/[\w.-]+\.cfg$/.test(name)) await fs.access(file(name));
            }
            tools.push([await openOcdExecutable(server.executable && expand(server.executable),cwd),'--version']);
        } else {
            await fs.access(server.bin?file(server.bin):file(cfg.program).replace(/\.[^./\\]+$/,'')+'.bin');
            tools.push([server.executable||process.env.LUCH_QEMU||'qemu-system-arm','--version'],
                [server.python||(process.platform==='win32'?'python':'python3'),'--version']);
        }
    }
    for(const [tool,arg] of tools) {
        const command=expand(tool);
        const {stdout,stderr}=await execFile(command,[arg],{cwd,timeout:4000,maxBuffer:65536,windowsHide:true});
        details.push((stdout||stderr).trim().split(/\r?\n/)[0] || command);
    }
    if(server.mode==='external') {const address=expand(server.gdbAddress);await tcp(address);details.push('TCP reachable · '+address);}
    return details;
}
module.exports={validate,preflight,endpoint};
