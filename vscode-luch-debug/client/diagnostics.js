'use strict';
const v = require('vscode');

function diagnostics(context, active, status, changed) {
    function field(name,value,children) {
        const row = new v.TreeItem(String(name), children?.length ? v.TreeItemCollapsibleState.Collapsed : v.TreeItemCollapsibleState.None);
        row.description = value === undefined ? undefined : String(value);
        row.tooltip = [row.label,row.description].filter(Boolean).join(' · ');
        row.children = children;
        return row;
    }
    function register(id,request,render) {
        let stamp, pending;
        context.subscriptions.push(v.window.registerTreeDataProvider(id, {
            onDidChangeTreeData: changed.event, getTreeItem: row=>row,
            async getChildren(parent) {
                if(parent) return parent.children || [];
                const session=active(), info=status(session);
                if(!session || !info?.ready || info.state!=='HALTED') {
                    stamp=undefined;
                    return [field('Pause the target to inspect')];
                }
                const key=[session.id,info.generation,info.stopEpoch].join(':');
                if(key!==stamp) {
                    stamp=key;
                    pending=session.customRequest(request).then(render).catch(e=>[field(e.message)]);
                }
                const rows=await pending;
                return active()?.id===session.id && status(session)?.state==='HALTED' && status(session)?.stopEpoch===info.stopEpoch ? rows : [];
            }
        }));
    }
    register('luch.fault','luch.fault.snapshot',result=>result.rows.map(r=>field(r.name,r.value)));
    register('luch.rtos','luch.rtos.snapshot',result=>{
        const rows=result.tasks.map(t=>field('Task '+t.id,t.state+' · priority '+t.priority,
            Object.entries(t).map(([k,val])=>field(k,['saved_sp','stack_low','stack_high'].includes(k)?'0x'+val.toString(16):val))));
        for(const resource of result.resources) rows.push(field('Resource '+resource.id,'Owner '+resource.owner));
        return rows.length?rows:[field('No registered tasks or resources')];
    });
}
module.exports={diagnostics};
