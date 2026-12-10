'use strict';
const api = acquireVsCodeApi();
const main = document.querySelector('main');
const sections = {
    Main: [['name','Name'],['request','Request',['launch','attach']],['program','Program (ELF)'],['cwd','Working directory'],['preLaunchTask','Build task']],
    'Target Manager': [['device','Device'],['targetId','Target or probe ID'],['svdPath','CMSIS-SVD file'],
        ['server.interface','Probe interface',['swd','jtag']],['server.adapterSpeedKHz','Adapter speed (kHz)','number']],
    Debugger: [['gdbPath','GDB executable'],['server.kind','Server',['qemu','openocd']],['server.mode','Ownership',['managed','external']],
        ['server.gdbAddress','External GDB host:port'],['server.executable','Server executable'],['server.configFiles','OpenOCD config files','json'],
        ['server.gdbPort','Managed GDB port','number'],['server.startupTimeoutMs','Startup timeout (ms)','number'],
        ['server.llvmBin','LLVM directory'],['server.bin','QEMU binary image'],['server.python','QEMU launcher Python']],
    Startup: [['stopOnEntry','Stop on entry','bool'],['runToEntryPoint','Entry symbol'],['flashOnLaunch','Flash on launch','bool'],
        ['verifyFlash','Verify image','bool'],['haltOnAttach','Allow halt on attach','bool'],['resetMode','Reset',['system']]],
    Live: [['live.enabled','Enable sampling','bool'],['live.transport','Running SRAM reads',['auto','openocd-tcl']],['live.intervalMs','Sampling interval (ms)','number'],['live.dwarfdumpPath','LLVM DWARF inspector'],
        ['live.maxBytesPerCycle','Bytes per cycle','number'],['live.maxReadRequestsPerCycle','Reads per cycle','number'],
        ['live.historySeconds','History duration (s)','number']],
    Advanced: [['sourceFileMap','Source prefix map','json'],['disconnectPolicy','Disconnect policy',['resume','leaveHalted']]]
};
function el(tag, text, parent) {
    const node = document.createElement(tag);
    if (text !== undefined) node.textContent = text;
    parent?.append(node);
    return node;
}
let activeSection='Main';
function render(initial) {
    main.replaceChildren();
    const cfg = structuredClone(initial);
    el('h1',cfg.name,main);
    const nav = el('nav',undefined,main), fields = el('section',undefined,main);
    nav.setAttribute('aria-label','Profile sections');
    const status = el('p','',main);
    status.setAttribute('role','alert');
    const footer = el('footer',undefined,main);
    let collect = () => {};
    function show(tab) {
        try { collect(); } catch(e) { status.textContent=e.message; return; }
        status.textContent='';
        activeSection=tab;
        for(const button of nav.children) button.setAttribute('aria-pressed',String(button.textContent===tab));
        fields.replaceChildren();
        const readers = [];
        if(tab==='Target Manager') {
            const label=el('label','STM32F407 probe preset ',fields);
            const select=el('select',undefined,label);
            for(const title of ['Select a preset…','Discovery ST-Link (SWD)','CMSIS-DAP (SWD)','J-Link (SWD)','J-Link (JTAG)']) el('option',title,select);
            select.onchange=()=>{
                if(!select.selectedIndex) return;
                readers.forEach(read=>read());
                const index=select.selectedIndex;
                cfg.device='STM32F407VG';
                cfg.server={...cfg.server,kind:'openocd',mode:'managed'};
                cfg.request='launch';
                if(index===1) {
                    cfg.server.configFiles=['${workspaceFolder}/examples/f4discovery-debugger/openocd.cfg'];
                    delete cfg.server.interface;
                } else {
                    cfg.server.interface=index===4?'jtag':'swd';
                    cfg.server.configFiles=[index===2?'interface/cmsis-dap.cfg':'interface/jlink.cfg','target/stm32f4x.cfg'];
                }
                collect=()=>{};
                show(tab);
            };
        }
        for (const [key,label,kind] of sections[tab]) {
            const [parent, child] = key.split('.');
            const val = child ? cfg[parent]?.[child] : cfg[parent];
            const container = el('p',undefined,fields);
            container.className='field';
            const l = el('label',label+' ',container);
            const options = kind === 'bool' ? ['true','false'] : Array.isArray(kind) ? kind : null;
            const input = el(options ? 'select' : kind === 'json' ? 'textarea' : 'input',undefined,l);
            if (['program','svdPath','server.configFiles'].includes(key)) {
                input.dataset.field=key;
                el('button','Browse…',container).onclick=()=>api.postMessage({action:'browse',field:key});
            }
            if (options) {
                el('option','',input);
                input.options[0].textContent='Use default';
                input.options[0].value='';
                options.forEach(x => el('option',x,input));
            } else if (kind === 'number') input.type='number';
            input.value = val === undefined ? '' : kind === 'json' ? JSON.stringify(val,null,2) : String(val);
            readers.push(() => {
                const raw = input.value.trim();
                let value = raw;
                if (raw && kind==='json') value=JSON.parse(raw);
                if (raw && kind==='number') { value=Number(raw); if (!Number.isInteger(value)) throw Error('Invalid '+label); }
                if (raw && kind==='bool') value=raw==='true';
                const dest = child ? (cfg[parent] || (raw ? (cfg[parent]={}) : {})) : cfg;
                if (!raw) delete dest[child || parent]; else dest[child || parent]=value;
            });
        }
        if (tab === 'Advanced') {
            const details=el('details',undefined,fields);
            el('summary','Complete profile (JSON)',details);
            el('pre',JSON.stringify(cfg,null,2),details);
        }
        collect = () => readers.forEach(fn => fn());
    }
    for (const tab of Object.keys(sections)) el('button',tab,nav).onclick = () => show(tab);
    for (const [action,label] of [['apply','Apply'],['revert','Revert'],['debug','Debug'],['open','Open launch.json'],['check','Test connection']]) {
        const button=el('button',label,footer);
        if(action==='apply') button.className='primary';
        button.onclick = () => {
            try { if (!['revert','open'].includes(action)) collect(); api.postMessage({action,config:cfg}); }
            catch (e) { status.textContent=e.message; }
        };
    }
    show(activeSection);
}
window.addEventListener('message', event => {
    const {config,field,paths}=event.data;
    if(config) render(config);
    else if(Array.isArray(paths)) {
        const input=[...main.querySelectorAll('[data-field]')].find(node=>node.dataset.field===field);
        if(input) input.value=field==='server.configFiles'?JSON.stringify(paths):paths[0];
    }
});
api.postMessage({action:'ready'});
