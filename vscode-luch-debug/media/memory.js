'use strict';
const api=acquireVsCodeApi();
const main=document.querySelector('main');
function el(tag,text,parent=main) {
    const node=document.createElement(tag);
    if(text!==undefined) node.textContent=text;
    parent.append(node);return node;
}
function button(parent,text,fn) {el('button',text,parent).onclick=fn;}
function input(parent,label,value,type='text') {
    const elem=el('input',undefined,el('label',label+' ',parent));
    elem.type=type;elem.value=value;return elem;
}
const nav=el('form'), address=input(nav,'Address or static symbol','0x20000000'), size=input(nav,'Bytes','128','number');
size.min=1;size.max=256;
const width=el('select',undefined,el('label','Element ',nav));
for(const n of [1,2,4,8]) el('option',n*8+' bit',width).value=n;
width.onchange=draw;
const go=el('button','Go',nav); go.type='submit'; go.className='primary';
let model, offset=0;
const post=(action,body={})=>api.postMessage({action,...body});
function page(delta) {offset+=delta;post('go',{expression:address.value,count:Number(size.value),offset});}
nav.onsubmit=e=>{e.preventDefault();offset=0;page(0);};
const controls=el('div');
controls.className='toolbar';
button(controls,'Previous page',()=>page(-Number(size.value)));
button(controls,'Next page',()=>page(Number(size.value)));
button(controls,'Refresh',()=>post('refresh'));
button(controls,'Save readable bytes…',()=>post('save'));
const live=input(controls,'Live refresh','', 'checkbox');
live.onchange=()=>post('live',{enabled:live.checked});
const status=el('p'), viewport=el('div'), grid=el('table',undefined,viewport);
viewport.className='table-scroll';
status.className='caption';
grid.setAttribute('aria-label','SRAM page');
const edit=el('form'), index=input(edit,'Byte offset','0','number'), bytes=input(edit,'New hex bytes','');
const apply=el('button','Apply…',edit);
edit.className='write-form';
edit.onsubmit=e=>{e.preventDefault();post('write',{index:Number(index.value),hex:bytes.value.replace(/\s+/g,'')});};
function draw() {
    grid.replaceChildren();
    if(!model) {edit.hidden=true;return;}
    const amount=Number(width.value), header=el('tr',undefined,grid);
    for(const text of ['Address','Hex · little endian','ASCII']) el('th',text,header);
    for(let i=0;i<model.count;i+=16) {
        const row=el('tr',undefined,grid);
        el('td','0x'+(Number(model.address)+i).toString(16).padStart(8,'0'),row);
        const groups=[];
        for(let j=i;j<Math.min(i+16,model.count);j+=amount) {
            const group=Array.from({length:Math.min(amount,model.count-j)},(_,k)=>model.bytes[j+k]?.toString(16).padStart(2,'0')??'??');
            groups.push(group.reverse().join(''));
        }
        el('code',groups.join(' '),el('td',undefined,row));
        const ascii=Array.from({length:Math.min(16,model.count-i)},(_,k)=>{
            const b=model.bytes[i+k];return b===undefined?'?':b>=32&&b<=126?String.fromCharCode(b):'.';
        }).join('');
        el('code',ascii,el('td',undefined,row));
    }
    edit.hidden=model.state!=='HALTED';
    index.min=0;index.max=model.bytes.length-1;
}
window.addEventListener('message',e=>{
    const data=e.data;
    if(data.notice) status.textContent=data.notice;
    if(data.clear) {model=undefined;draw();}
    if(data.page) {
        const first=!model;
        model=data;offset=data.offset;
        if(first || document.activeElement!==address) address.value=data.expression;
        if(document.activeElement!==size) size.value=data.count;
        live.checked=data.live;live.disabled=!data.runningAvailable;
        status.textContent=data.state+' · '+data.bytes.length+'/'+data.count+' bytes · '+new Date(data.time).toLocaleTimeString();
        draw();
    }
});
edit.hidden=true;
post('ready');
