'use strict';
(() => {
    const api=acquireVsCodeApi(), root=document.querySelector('main.rtos');
    let received, frame={}, frozen=false, tab='Tasks', sort='id', direction=1, windowSec=5, offset=0, selection;
    const post=type=>api.postMessage({type});
    const el=(tag,text,cls)=>{const n=document.createElement(tag);if(text!=null)n.textContent=text;if(cls)n.className=cls;return n;};
    function button(text,fn) {const b=el('button',text);b.type='button';b.onclick=fn;return b;}
    const bar=el('div',null,'rt-toolbar'), status=el('strong'), detail=el('span',null,'rt-meta');
    const freeze=button('Freeze screen',()=>{frozen=!frozen;freeze.textContent=frozen?'Unfreeze':'Freeze screen';if(!frozen) render(received);});
    const record=button('Record',()=>post(received?.recording?'stop':'record'));
    const replay=button('Open recording…',()=>post(received?.offline?'back':'replay'));
    const play=button('Play',()=>post('play')),next=button('Next interval',()=>post('next'));
    bar.append(status,detail,freeze,record,replay,play,next);
    const notice=el('div',null,'rt-notice'),nav=el('div',null,'rt-tabs'), filter=el('input');
    filter.type='search';filter.placeholder='Filter by name or ID';filter.setAttribute('aria-label','Filter tasks or events');
    const buttons={};
    for(const name of ['Tasks','Dashboard','Timeline','Events']) {
        buttons[name]=button(name,()=>{tab=name;paint();});nav.append(buttons[name]);
    }
    nav.append(filter);
    const content=el('section'), footer=el('div',null,'rt-meta rt-footer');
    root.append(bar,notice,nav,content,footer);filter.oninput=paint;
    const kinds=['','Sleep','Semaphore','Mutex','Queue receive','Queue send','Request reply','Request accept'];
    const names=['','Switch','State','Priority','Wait complete'];
    const states=['Inactive','Ready','Waiting'];
    const results=['None','Success','Timeout','Cancelled','Error'];
    const shown=n=>n==null?'—':String(n);
    function byId(id) {const t=(frame.halted||frame.snapshot)?.tasks.find(x=>x.id===id);return t?.name||('Task '+id);}
    function matches(...parts) {const q=filter.value.trim().toLowerCase();return !q||parts.join(' ').toLowerCase().includes(q);}
    function table(headers) {
        const node=el('table'), tr=el('tr'), head=el('thead'),body=el('tbody');
        for(const [key,title] of headers) {
            const th=el('th');
            if(key) {
                th.setAttribute('aria-sort',sort===key?(direction===1?'ascending':'descending'):'none');
                th.append(button(title+(key===sort?(direction===1?' ▴':' ▾'):''),()=>{
                    if(sort===key)direction=-direction;else{sort=key;direction=1;}paint();
                }));
            } else th.textContent=title;
            tr.append(th);
        }
        head.append(tr);node.append(head,body);content.append(node);return body;
    }
    function row(body,fields,current=false) {
        const tr=el('tr');if(current)tr.className='rt-current';
        for(const value of fields) tr.append(el('td',shown(value)));
        body.append(tr);
    }
    function tasks() {
        const halt=frame.halted, snap=halt||frame.snapshot;
        if(!snap) {content.append(el('p',frame.offline?'No verified snapshot in this recording.':'Start a Luch RTOS session or open a recording.','rt-meta'));return;}
        const cols=[['name','Task'],['id','ID'],['state','Logical state'],['context','Assigned context'],
            ['base','Base priority'],['priority','Effective priority'],['wait','Wait / object'],
            ['share','Context time share'],['switches','Assignments'],['stack','Stack, B'],['peak','Peak estimate, B']];
        const body=table(cols);
        const rows=snap.tasks.map(t=>{
            const context=t.id===snap.current?'Running':'';
            const waiting=halt?t.state==='BLOCKED':t.state===2;
            return {name:t.name||('Task '+t.id),id:t.id,state:halt?({READY:'Ready',RUNNING:'Ready',BLOCKED:'Waiting'}[t.state]||t.state):states[t.state],
                context,base:t.base_priority,priority:t.priority,wait:waiting?(kinds[t.wait_kind]||'Wait')+(t.wait?' #'+t.wait:''):'',
                share:halt?null:frame.metrics?.[t.id],switches:t.flags&8?t.switches:null,stack:halt?t.stack_high-t.stack_low:t.stack_bytes,
                peak:t.flags&1?t.stack_peak:null};
        }).filter(t=>matches(t.name,t.id,t.state,t.wait,t.context));
        rows.sort((a,b)=>{const x=a[sort],y=b[sort];if(x==null)return y==null?0:1;if(y==null)return -1;
            if(sort==='switches')return direction*(BigInt(x)<BigInt(y)?-1:BigInt(x)>BigInt(y)?1:0);
            return direction*(typeof x==='number'?x-y:String(x).localeCompare(String(y),undefined,{numeric:true}));});
        for(const t of rows) row(body,cols.map(([k])=>k==='share' && t.share!=null?t.share.toFixed(2)+'%':t[k]),!!t.context);
        if(!rows.length) content.append(el('p','No matching tasks.','rt-meta'));
        if(halt?.resources?.length) content.append(el('p',halt.resources.map(r=>'Mutex '+r.id+' · '+(r.owner?byId(r.owner):'unowned')).join('     '),'rt-meta'));
    }
    function eventText(e) {
        if(e.type===1)return (e.a?byId(e.a):'Startup')+' → '+byId(e.b);
        if(e.type===2)return (states[e.b&65535]||'?')+(e.b>>>16?' · '+kinds[e.b>>>16]:'')+(e.c?' #'+e.c:'');
        if(e.type===3)return (e.b&65535)+' → '+(e.b>>>16)+' (base '+e.c+')';
        return (results[e.b]||String(e.b))+(e.c?' #'+e.c:'');
    }
    function events() {
        const body=table([[null,'Seq'],[null,'Target ticks'],[null,'Event'],[null,'Task'],[null,'Details']]);
        const list=(frame.events||[]).filter(e=>matches(e.seq,e.a,byId(e.a),byId(e.type===1?e.b:e.a),names[e.type],eventText(e)));
        for(const e of list.slice(-250).reverse())row(body,[e.seq,e.ticks,names[e.type],byId(e.a),eventText(e)]);
        if(!list.length)content.append(el('p','No matching verified events.','rt-meta'));
    }
    function dashboard() {
        const samples=frame.intervals||[], snap=frame.snapshot;
        if(!samples.length || !snap || !frame.hz) {
            content.replaceChildren(el('p','Waiting for two live snapshots with target timestamps.','rt-meta'));
            return;
        }
        const end=BigInt(snap.ticks), duration=30n*BigInt(frame.hz), start=end-duration;
        const style=getComputedStyle(document.body);
        const theme=(key,fallback)=>style.getPropertyValue('--vscode-'+key).trim()||fallback;
        const palette=['blue','green','orange','purple','yellow','red'].map((key,i)=>
            theme('charts-'+key,['#3794ff','#89d185','#d18616','#b180d7','#cca700','#f14c4c'][i]));
        palette.push(theme('terminal-ansiCyan','#29b8db'),theme('terminal-ansiMagenta','#bc3fbc'));
        const tasks=snap.tasks.filter(t=>matches(t.name,t.id)).map(t=>({
            name:byId(t.id)+' #'+t.id,color:palette[(t.id-1)%palette.length],value:p=>p.shares[t.id]
        }));
        const omitted=Math.max(0,tasks.length-12);
        if(omitted) {
            const latest=samples.at(-1);
            tasks.sort((a,b)=>(b.value(latest)??-1)-(a.value(latest)??-1));
            tasks.length=12;
        }
        const layout=JSON.stringify([omitted,...tasks.map(t=>t.name)]);
        let grid=content.firstElementChild;
        const rebuild=grid?.dataset.layout!==layout;
        if(rebuild) {
            grid=el('div',null,'rt-dashboard');
            grid.dataset.layout=layout;
            content.replaceChildren(grid);
        }
        let panelIndex=0;
        function panel(title,series,unit,limit,wide=false) {
            if(rebuild) {
                const card=el('article',null,wide?'rt-chart rt-chart-wide':'rt-chart');
                const canvas=el('canvas'), legend=el('ul');
                canvas.setAttribute('role','img');canvas.setAttribute('aria-label',title+' over the last 30 seconds');
                for(const line of series) {
                    const item=el('li');
                    item.append(el('span',null,'rt-swatch'),el('span',line.name),el('b'));
                    legend.append(item);
                }
                card.append(el('h3',title),canvas,legend);grid.append(card);
            }
            const card=grid.children[panelIndex++], canvas=card.querySelector('canvas'), legend=card.querySelector('ul');
            const width=Math.max(160,canvas.clientWidth), height=124, scale=window.devicePixelRatio||1;
            if(canvas.width!==Math.round(width*scale)) canvas.width=Math.round(width*scale);
            if(canvas.height!==Math.round(height*scale)) canvas.height=Math.round(height*scale);
            const ctx=canvas.getContext('2d');ctx.setTransform(scale,0,0,scale,0,0);ctx.clearRect(0,0,width,height);
            const left=34,right=width-9,top=10,bottom=height-22;
            const max=limit||Math.max(1,...samples.map(p=>Math.ceil(p.rate||0)));
            const x=t=>left+Number(BigInt(t)-start)/Number(duration)*(right-left);
            ctx.font='11px system-ui';ctx.textBaseline='middle';ctx.textAlign='left';
            for(let i=0;i<=2;i++) {
                const y=bottom-i*(bottom-top)/2;
                ctx.fillStyle=theme('editorWidget-border','#595959');ctx.fillRect(left,y,right-left,1);
                ctx.fillStyle=style.color;ctx.fillText(String(Math.round(i*max/2)),2,y);
            }
            ctx.fillText('−30 s',left,height-8);ctx.fillText('−15 s',(right+left)/2-12,height-8);
            ctx.textAlign='right';ctx.fillText('0 s',right,height-8);
            for(const [index,line] of series.entries()) {
                ctx.beginPath();ctx.strokeStyle=line.color;ctx.lineWidth=1.8;
                let lastEnd;
                for(const p of samples) {
                    const value=line.value(p);
                    if(!Number.isFinite(value) || BigInt(p.end)<=start) {lastEnd=undefined;continue;}
                    const y=bottom-value/max*(bottom-top), a=Math.max(left,x(p.start));
                    if(lastEnd===p.start) ctx.lineTo(a,y); else ctx.moveTo(a,y);
                    ctx.lineTo(x(p.end),y);lastEnd=p.end;
                }
                ctx.stroke();
                const item=legend.children[index];
                item.firstElementChild.style.backgroundColor=line.color;
                const value=samples.at(-1).end===snap.ticks?line.value(samples.at(-1)):null;
                item.lastElementChild.textContent=Number.isFinite(value)?value.toFixed(1)+unit:'—';
            }
        }
        panel('System load',[{name:'Non-idle context time',color:palette[1],value:p=>p.load}],'%',100);
        panel('Context assignments',[{name:'Assignments per second',color:palette[0],value:p=>p.rate}],' /s');
        if(!tasks.length) {
            if(rebuild) grid.append(el('p','No matching tasks.','rt-meta'));
            return;
        }
        panel('Time by task',tasks,'%',100,true);
        for(const task of tasks) panel(task.name,[{...task,name:'Context time'}],'%',100);
        if(rebuild && omitted) grid.append(el('p',omitted+' more tasks. Use the filter to narrow the list.','rt-meta'));
    }
    function timeline() {
        if(!frame.hz || !frame.through || !frame.snapshot) {content.append(el('p','Waiting for a verified baseline.','rt-meta'));return;}
        const ctl=el('div',null,'rt-timeline-controls'), range=el('span',null,'rt-meta');
        function move(delta){offset=Math.max(0,Math.min(30,offset+delta));paint();}
        ctl.append(button('−',()=>{windowSec=Math.min(30,windowSec*2);paint();}),button('+',()=>{windowSec=Math.max(.01,windowSec/2);paint();}),
            button('←',()=>move(windowSec/2)),button('→',()=>move(-windowSec/2)),button('Latest',()=>{offset=0;selection=null;paint();}),range);
        content.append(ctl);
        const end=BigInt(frame.through)-BigInt(Math.round(offset*frame.hz));
        const duration=BigInt(Math.max(1,Math.round(windowSec*frame.hz))), start=end-duration;
        range.textContent='MCU '+start+' … '+end+' ticks  ·  '+windowSec+' s'+(selection?'  ·  Selected '+selection.join(' … ')+' ticks':'');
        const list=frame.snapshot.tasks.filter(t=>matches(t.name,t.id));
        if(list.length>32) {
            content.append(el('p',(list.length-32)+' more tasks. Use the filter to narrow the list.','rt-meta'));
            list.length=32;
        }
        function group(rows,key) {
            const result=new Map();
            for(const row of rows||[]) {
                const id=row[key];
                if(!result.has(id)) result.set(id,[]);
                result.get(id).push(row);
            }
            return result;
        }
        const spans=group(frame.spans,'id'), eventsByTask=group(frame.events,'a');
        const canvas=el('canvas');canvas.setAttribute('aria-label','Timeline of assigned context and logical state for each task');content.append(canvas);
        const width=Math.max(240,content.clientWidth),height=list.length*34+30, gutter=112, plot=width-gutter-8;
        const scale=devicePixelRatio||1;canvas.width=Math.ceil(width*scale);canvas.height=Math.ceil(height*scale);
        // CSS sets the display width. The intrinsic aspect ratio preserves row height on resize.
        const c=canvas.getContext('2d');c.scale(scale,scale);
        const style=getComputedStyle(document.body);
        const color=(key,fallback)=>style.getPropertyValue('--vscode-'+key).trim()||fallback;
        const fg=color('foreground','#bbb'), muted=color('descriptionForeground','#888');
        const colors={Running:color('charts-blue','#499ad8'),Ready:color('charts-green','#659864'),Waiting:color('charts-yellow','#c79a44'),Inactive:muted};
        const x=t=>gutter+Number(BigInt(t)-start)/Number(duration)*plot;
        c.font='12px system-ui';c.fillStyle=muted;
        for(let i=0;i<5;i++){const pos=gutter+plot*i/4;c.fillRect(pos,15,1,height-15);c.fillText(((i/4-1)*windowSec).toFixed(2)+'s',Math.min(pos,width-36),12);}
        list.forEach((t,i)=>{
            const y=24+34*i;
            c.fillStyle=fg;c.fillText(byId(t.id)+' #'+t.id,0,y+12,gutter-3);
            for(const span of spans.get(t.id)||[]) {
                if(BigInt(span.end)<start || BigInt(span.start)>end)continue;
                const left=Math.max(gutter,x(span.start)),right=Math.min(width-8,x(span.end));
                c.fillStyle=colors[span.value];c.fillRect(left,y+(span.kind==='context'?0:13),Math.max(1,right-left),span.kind==='context'?10:5);
            }
            for(const e of eventsByTask.get(t.id)||[]) if((e.type===3||e.type===4) && BigInt(e.ticks)>=start && BigInt(e.ticks)<=end) {
                c.fillStyle=e.type===3?color('charts-purple','#ab82cc'):fg;c.fillRect(x(e.ticks),y+18,2,5);
            }
        });
        for(const m of frame.marks||[]) if(m.ticks && BigInt(m.ticks)>=start && BigInt(m.ticks)<=end) {
            c.fillStyle=color('charts-orange','#d88646');c.fillRect(x(m.ticks),18,2,height-18);
        }
        if(selection){c.globalAlpha=.22;c.fillStyle=fg;const a=Math.max(gutter,x(selection[0])),b=Math.min(width-8,x(selection[1]));if(b>a)c.fillRect(a,16,b-a,height-16);c.globalAlpha=1;}
        const at=e=>start+BigInt(Math.round(Math.min(1,Math.max(0,(e.offsetX-gutter)/plot))*Number(duration)));
        let drag;
        canvas.onpointerdown=e=>{drag=at(e);canvas.setPointerCapture(e.pointerId);};
        canvas.onpointerup=e=>{if(drag===undefined)return;const t=at(e);selection=(t<drag?[t,drag]:[drag,t]).map(String);drag=undefined;paint();};
        content.append(el('p','Upper bar · assigned context     Lower bar · ready (green) / waiting (yellow)     Blank · unobserved     Markers · priority / wait completion','rt-meta'));
        for(const m of (frame.marks||[]).slice(-5))content.append(el('span',(m.ticks||'—')+' · '+m.reason+'   ','rt-meta'));
    }
    function paint() {
        for(const [name,b] of Object.entries(buttons)) b.setAttribute('aria-pressed',String(name===tab));
        if(tab==='Dashboard') {dashboard();return;}
        content.replaceChildren();if(tab==='Tasks')tasks();else if(tab==='Timeline')timeline();else events();
    }
    function age() {if(!frame.state)return;detail.textContent=(frame.halted?'Tick '+frame.halted.tick:frame.snapshot?'Capture '+frame.snapshot.ticks+' ticks':'')+
        (frame.age!=null && !frame.halted?'  ·  age '+(Math.max(0,Date.now()-frame.age)/1000).toFixed(1)+' s':'');}
    function render(data) {
        if(!data)return;
        frame=data;status.textContent=data.state;age();notice.textContent=[data.reason,data.recordError].filter(Boolean).join(' · ');
        notice.hidden=!notice.textContent;record.textContent=data.recording?'Stop · '+data.recording:'Record';record.disabled=!!data.offline||data.state==='Disconnected';
        replay.disabled=!!data.recording;
        replay.textContent=data.offline?'Back to target':'Open recording…';
        play.hidden=next.hidden=!data.offline;play.disabled=next.disabled=data.end;play.textContent=data.playing?'Pause playback':'Play';
        const c=data.counts||{};footer.textContent='Trace through '+shown(data.through)+' ticks   ·   Missed '+(c.missed||0)+'   ·   Unavailable '+(c.unavailable||0)+'   ·   Transport errors '+(c.errors||0)+'   ·   Resyncs '+(c.resync||0);
        if(tab==='Dashboard') {paint();return;}
        const top=root.scrollTop,left=content.scrollLeft;
        paint();
        root.scrollTop=top;content.scrollLeft=left;
    }
    window.addEventListener('message',e=>{if(e.data.type==='display'){received=e.data;if(!frozen||frame.offline!==received.offline)render(received);}});
    window.addEventListener('resize',()=>{if(tab==='Timeline'||tab==='Dashboard')paint();});
    setInterval(()=>{if(!frozen)age();},500);post('ready');
})();
