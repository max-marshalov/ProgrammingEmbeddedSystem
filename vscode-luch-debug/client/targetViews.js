'use strict';
const v = require('vscode');

function item(label, kind, sessionId, expandable=false) {
    const row = new v.TreeItem(label, expandable ? v.TreeItemCollapsibleState.Collapsed : v.TreeItemCollapsibleState.None);
    return Object.assign(row, {kind, sessionId});
}
function group(name) {
    if (/^(r(?:1[0-5]|[0-9])|pc|sp|lr|[cx]?psr)$/i.test(name)) return 'Core';
    if (/^(s\d+|d\d+|fpscr|fpexc)$/i.test(name)) return 'FPU';
    if (/^(msp|psp|control|primask|faultmask|basepri|[aix]psr)$/i.test(name)) return 'System';
    return 'Other';
}
function formatted(value, format) {
    if (!/^0x[0-9a-f]+$/i.test(value)) return value;
    const number = BigInt(value);
    return format === 'decimal' ? number.toString() : format === 'binary' ? '0b'+number.toString(2) : value;
}

function targetViews(context, command, active, status, changed) {
    const sessions = new Map();
    const cacheFor = session => {
        if (!sessions.has(session.id)) sessions.set(session.id, {registers:new Map(), sfrValues:new Map(), filter:''});
        return sessions.get(session.id);
    };
    const storageKey = (session, group) => [group,session.workspaceFolder?.uri.toString(),session.name].join('|');
    const same = (session, row) => session && (!row || row.sessionId === session.id);
    const own = (...entries) => context.subscriptions.push(...entries);

    async function cpu(row) {
        const session = active(), info = status(session);
        if (!same(session,row) || !info?.ready) return [];
        const cache = cacheFor(session);
        const stamp = info.generation+':'+info.stopEpoch;
        if (info.state === 'HALTED' && stamp !== cache.cpuStamp) {
            if (cache.loadingStamp !== stamp) {
                cache.loadingStamp = stamp;
                cache.loading = session.customRequest('luch.registers.list').then(({registers}) => {
                    const state = status(session);
                    if (state?.state !== 'HALTED' || stamp !== state.generation+':'+state.stopEpoch) return;
                    cache.previous = cache.registers;
                    cache.registers = new Map(registers.map(r => [r.name,r.value]));
                    cache.cpuStamp = stamp;
                }).finally(() => { if(cache.loadingStamp===stamp) cache.loadingStamp=undefined; });
            }
            await cache.loading;
        }
        if (!same(active(),row) || active()?.id!==session.id) return [];
        if (!row) return [...new Set([...cache.registers.keys()].map(group))].map(name=>item(name,'group',session.id,true));
        if (row.kind !== 'group') return [];
        const format = context.workspaceState.get(storageKey(session,'register-format'),'hex');
        return [...cache.registers].filter(([name])=>group(name)===row.label).map(([name,value])=>{
            const reg=item(name,'cpu',session.id);
            reg.value=value;
            reg.contextValue=/^r(?:1[0-2]|[0-9])$/i.test(name)?'luchCpuWritable':'luchCpu';
            reg.description=formatted(value,format)+(status(session)?.state==='HALTED'?'':' · stale');
            if(cache.previous?.has(name) && cache.previous.get(name)!==value) reg.iconPath=new v.ThemeIcon('diff-modified');
            return reg;
        });
    }
    async function catalog(session, cache) {
        if (!cache.catalog) cache.catalog=session.customRequest('luch.sfr.list').catch(e=>{cache.catalog=undefined;throw e;});
        return cache.catalog;
    }
    function registerItem(session, reg, favorites, cache) {
        const row=item(reg.id,'sfr',session.id,reg.hasFields);
        row.reg=reg;
        row.contextValue=reg.reason?'luchSfrRestricted':'luchSfrReadable';
        row.tooltip=[reg.description,reg.reason].filter(Boolean).join('\n');
        const sample=cache.sfrValues.get(reg.id);
        const state=status(session);
        const stale=sample && (state?.state!=='HALTED' || sample.epoch!==state.stopEpoch || sample.generation!==state.generation);
        row.description=[reg.address,sample?.value,stale?'stale':''].filter(Boolean).join(' · ');
        if(favorites.includes(reg.id)) row.iconPath=new v.ThemeIcon('star-full');
        return row;
    }
    async function peripherals(row) {
        const session=active(), info=status(session);
        if (!same(session,row) || !info?.ready) return [];
        if (!session.configuration.svdPath) return [new v.TreeItem('Select a CMSIS-SVD file in the debug profile')];
        const cache=cacheFor(session);
        const {registers,warnings}=await catalog(session,cache);
        if(active()?.id!==session.id) return [];
        const favorites=context.workspaceState.get(storageKey(session,'sfr-favorites'),[]);
        const filtered=registers.filter(r=>r.id.toLowerCase().includes(cache.filter));
        if (!row) {
            const names=[...new Set(filtered.map(r=>r.id.split('.')[0]))];
            const roots=names.map(name=>item(name,'peripheral',session.id,true));
            if(favorites.length) roots.unshift(item('Favorites','favorites',session.id,true));
            if(warnings?.length) roots.push(item('Unsupported SVD entries','warnings',session.id,true));
            return roots;
        }
        if(row.kind==='warnings') return warnings.map(message=>new v.TreeItem(message));
        if(row.kind==='peripheral' || row.kind==='favorites') return filtered
            .filter(reg=>row.kind==='favorites'?favorites.includes(reg.id):reg.id.startsWith(row.label+'.'))
            .map(reg=>registerItem(session,reg,favorites,cache));
        if(row.kind!=='sfr') return [];
        const {fields}=await session.customRequest('luch.sfr.describe',{id:row.reg.id});
        if(active()?.id!==session.id) return [];
        const sample=cache.sfrValues.get(row.reg.id);
        return fields.map(field=>{
            const fieldItem=item(field.name,'field',session.id);
            const high=field.offset+field.width-1;
            fieldItem.description='['+high+':'+field.offset+']';
            fieldItem.tooltip=field.description;
            if(sample){
                const n=(BigInt(sample.value)>>BigInt(field.offset)) & ((1n<<BigInt(field.width))-1n);
                fieldItem.description+=' '+(field.labels?.[n] || n.toString());
                if (info.state!=='HALTED'||sample.epoch!==info.stopEpoch||sample.generation!==info.generation) fieldItem.description+=' · stale';
            }
            return fieldItem;
        });
    }
    const registerTree=(id,getChildren)=>v.window.registerTreeDataProvider(id,{
        onDidChangeTreeData:changed.event,getTreeItem:row=>row,
        async getChildren(row) {
            try { return await getChildren(row); }
            catch(e) { return [new v.TreeItem(e.message)]; }
        }
    });
    own(registerTree('luch.registers',cpu),registerTree('luch.sfr',peripherals),
        v.debug.onDidTerminateDebugSession(s=>sessions.delete(s.id)));
    command('readSfr',async row=>{
        const s=active(), info=status(s);
        if(!same(s,row)||!row?.reg||info?.state!=='HALTED') return;
        const {value}=await s.customRequest('luch.sfr.read',{id:row.reg.id});
        cacheFor(s).sfrValues.set(row.reg.id,{value,epoch:info.stopEpoch,generation:info.generation});
        changed.fire();
    });
    command('favoriteSfr',async row=>{
        const s=active();
        if(!same(s,row)||!row?.reg) return;
        const key=storageKey(s,'sfr-favorites'), favorites=new Set(context.workspaceState.get(key,[]));
        if(!favorites.delete(row.reg.id)) favorites.add(row.reg.id);
        await context.workspaceState.update(key,[...favorites]);
        changed.fire();
    });
    command('filterSfr',async()=>{
        const s=active(); if(!s) return;
        const cache=cacheFor(s);
        const value=await v.window.showInputBox({prompt:'Filter peripheral or register names',value:cache.filter});
        if(value!==undefined) {cache.filter=value.trim().toLowerCase();changed.fire();}
    });
    command('registerFormat',async()=>{
        const s=active(); if(!s) return;
        const format=await v.window.showQuickPick(['hex','decimal','binary']);
        if(format) {await context.workspaceState.update(storageKey(s,'register-format'),format);changed.fire();}
    });
    command('copyRegister',async row=>{ if(same(active(),row) && row?.kind==='cpu') await v.env.clipboard.writeText(row.value); });
    command('writeRegister',async row=>{
        const s=active(), info=status(s);
        if(!same(s,row) || row?.contextValue!=='luchCpuWritable' || info?.state!=='HALTED') return;
        const value=await v.window.showInputBox({prompt:'New value for '+row.label,value:row.value,
            validateInput:x=>/^0x[0-9a-f]{1,8}$/i.test(x)?undefined:'Enter a 32-bit hexadecimal value'});
        if(!value || await v.window.showWarningMessage('Write '+value+' to '+row.label+'?',{modal:true},'Write')!=='Write' || s!==active()) return;
        await s.customRequest('luch.registers.write',{name:row.label,value,confirmed:true,generation:info.generation,stopEpoch:info.stopEpoch});
        cacheFor(s).cpuStamp=undefined;
        changed.fire();
    });
}
module.exports={targetViews};
