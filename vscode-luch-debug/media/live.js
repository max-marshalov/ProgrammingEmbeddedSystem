'use strict';
const vscode = acquireVsCodeApi();
const main = document.querySelector('main');
const plotting = main.classList.contains('plot');
let last = {}, plot;
const records = new Map();

function el(tag, text, parent) {
    const node = document.createElement(tag);
    if (text !== undefined) node.textContent = text;
    parent.append(node);
    return node;
}
function action(id, expression) {
    vscode.postMessage({action:id, expression, sessionId:last.sessionId, revision:last.revision});
}
function button(parent, label, fn) {
    const node=el('button',label,parent);
    node.type='button';
    node.onclick=fn;
    return node;
}
const toolbar=el('div',undefined,main);
toolbar.className='toolbar';
const add=button(toolbar,'Add expression',()=>action('add'));
add.className='primary';
const pause=button(toolbar,'Pause sampling',()=>action('pause'));
const more=el('select',undefined,toolbar);
more.setAttribute('aria-label','More live actions');
for(const [id,title] of [['','More…'],['refresh','Sample now'],['plot','Open plot'],['csv','Export CSV']]) {
    if(plotting && id==='plot') continue;
    el('option',title,more).value=id;
}
more.onchange=()=>{if(more.value) action(more.value);more.value='';};
const status=el('div',undefined,main);
status.className='session-line';
const state=el('strong','Disconnected',status), metrics=el('span','',status);
const reason=el('p','',main);reason.className='notice';reason.hidden=true;
const enableTcl=button(main,'Enable running SRAM reads…',()=>action('enableTcl'));
enableTcl.hidden=true;
const filter=el('input',undefined,main);filter.type='search';filter.placeholder='Filter expressions';
filter.setAttribute('aria-label','Filter expressions');filter.className='filter';
const content=el('section',undefined,main);
content.className='readings';
const empty=el('p','',main);empty.className='empty';
filter.oninput=()=>renderRows(last.rows||[]);

function formatted(row) {
    if(row.label!==undefined) return row.label;
    if(['hex','binary'].includes(row.format) && /^-?\d+$/.test(row.value||'')) {
        const n=BigInt(row.value), hex=row.format==='hex';
        return (n<0n?'-':'')+(hex?'0x':'0b')+(n<0n?-n:n).toString(hex?16:2);
    }
    return row.value??'—';
}
function createRow(name) {
    const entry=el('article',undefined,content);
    const head=el('div',undefined,entry);head.className='reading';
    const enabled=el('input',undefined,head);enabled.type='checkbox';
    enabled.setAttribute('aria-label','Sample '+name);enabled.onchange=()=>action('toggle',name);
    const details=el('button',undefined,head);details.className='readout';
    details.setAttribute('aria-label','Details for '+name);
    const key=el('code',name,details);key.title=name;
    const value=el('output','',details);
    el('span','›',details).className='chevron';
    const extra=el('div',undefined,entry);extra.className='reading-details';extra.hidden=true;
    details.setAttribute('aria-expanded','false');
    details.onclick=()=>{extra.hidden=!extra.hidden;details.setAttribute('aria-expanded',String(!extra.hidden));};
    const meta=el('dl',undefined,extra), cells={};
    for(const label of ['Value','Type','Address','Sample','Time']) {
        el('dt',label,meta);cells[label]=el('dd','—',meta);
    }
    const actions=el('div',undefined,extra);actions.className='toolbar';
    const controls={};
    for(const [id,label] of [['edit','Edit'],['format','Format'],['expand','Expand fields'],['memory','Memory'],['remove','Remove']])
        controls[id]=button(actions,label,()=>action(id,name));
    return {entry,enabled,value,controls,cells};
}
function renderRows(rows) {
    const names=new Set(rows.map(r=>r.expression));
    for(const [name,rec] of records) if(!names.has(name)) {rec.entry.remove();records.delete(name);}
    const search=filter.value.trim().toLowerCase();
    let shown=0, previous=null;
    for(const row of rows) {
        const name=row.expression;
        if(!records.has(name)) records.set(name,createRow(name));
        const rec=records.get(name);
        const next=previous?previous.nextElementSibling:content.firstElementChild;
        if(next!==rec.entry) content.insertBefore(rec.entry,next);
        previous=rec.entry;
        rec.entry.hidden=!name.toLowerCase().includes(search);
        if(!rec.entry.hidden) shown++;
        rec.enabled.checked=row.enabled;
        rec.entry.classList.toggle('muted',!row.enabled);
        rec.value.textContent=row.stale && row.value!==undefined ? formatted(row)+' (last)' : formatted(row);
        rec.value.title=row.message||rec.value.textContent;
        rec.value.classList.toggle('changed',!!row.changed);
        rec.cells.Value.textContent=rec.value.textContent;
        rec.cells.Type.textContent=row.type||'—';
        rec.cells.Address.textContent=row.address||'—';
        rec.cells.Sample.textContent=row.message||row.quality||'—';
        rec.cells.Time.textContent=row.timestamp?new Date(row.timestamp).toLocaleTimeString():'—';
        rec.controls.expand.hidden=!row.children?.length;
        rec.controls.memory.hidden=!row.address;
    }
    empty.hidden=shown>0;
    empty.textContent=rows.length?'No matching expressions.':last.sessionId?'Add a variable to start watching it.':'Start a Luch session to inspect values.';
}

function draw(model) {
    if(last.sessionId!==model.sessionId) {records.clear();content.replaceChildren();plot=undefined;}
    last=model;
    state.textContent=model.state||'Disconnected';
    state.dataset.state=model.state||'';
    const notes=[model.paused?'Sampling paused':'',model.hz?model.hz.toFixed(1)+' Hz':'',model.skipped?model.skipped+' skipped':''];
    metrics.textContent=notes.filter(Boolean).join(' · ');
    reason.textContent=model.reason||'';
    reason.hidden=!model.reason;
    enableTcl.hidden=!model.canEnableTcl;
    for(const control of [add,pause,more]) control.disabled=!model.sessionId;
    pause.textContent=model.paused?'Resume sampling':'Pause sampling';
    filter.hidden=plotting||!model.rows?.length;
    if(plotting) {
        if(!plot) plot=new LivePlot(content,action);
        plot.update(model);
        empty.hidden=plot.rows.length>0;
        empty.textContent='Add a numeric expression to plot its samples.';
    } else renderRows(model.rows||[]);
}
window.addEventListener('message',e=>draw(e.data));
action('ready');
