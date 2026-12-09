'use strict';
/* Draw view-local windows over the adapter's measured timestamps. Changing the
 * cursor, scale or visible series never schedules a target read. */
class LivePlot {
    constructor(container, action) {
        this.container=container;
        this.action=action;
        this.samples=[];
        this.hidden=new Set();
        this.span=60000;
        this.end=null;
        this.frozen=null;
        this.tools=document.createElement('div');
        this.charts=document.createElement('div');
        this.tools.className='toolbar';
        this.charts.className='charts';
        container.replaceChildren(this.tools,this.charts);
        const control=(name,fn)=>{
            const button=document.createElement('button');
            button.textContent=name;button.onclick=fn;this.tools.append(button);return button;
        };
        control('Zoom in',()=>{this.span=Math.max(500,this.span/2);this.paint();});
        control('Zoom out',()=>{this.span=Math.min(3600000,this.span*2);this.paint();});
        control('Earlier',()=>{this.end=this.last()-this.span/2;this.paint();});
        control('Later',()=>{this.end=Math.min(this.latest(),this.last()+this.span/2);this.paint();});
        this.freeze=control('Freeze view',()=>{
            this.frozen=this.frozen?null:this.samples.slice();
            this.freeze.textContent=this.frozen?'Unfreeze view':'Freeze view';
            this.paint();
        });
        control('Follow latest',()=>{this.end=null;this.frozen=null;this.freeze.textContent='Freeze view';this.paint();});
        control('Clear history',()=>this.action('clear'));
        this.legend=document.createElement('fieldset');
        container.insertBefore(this.legend,this.charts);
        this.lines=new Map();
    }
    source() {return this.frozen||this.samples;}
    latest() {return this.source().at(-1)?.time||0;}
    last() {return this.end??this.latest();}
    update(data) {
        if(data.reset) {this.samples=[];this.frozen=null;this.end=null;this.freeze.textContent='Freeze view';}
        const start=this.samples.findIndex(sample=>sample.seq>=data.firstSeq);
        if(start<0) this.samples=[]; else if(start) this.samples.splice(0,start);
        this.samples.push(...(data.samples||[]));
        this.rows=(data.rows||[]).filter(row=>row.enabled && !row.children?.length);
        const ids=JSON.stringify(this.rows.map(row=>[row.expression,row.unit]));
        if(ids!==this.ids) {this.ids=ids;this.rebuild();}
        this.paint();
    }
    rebuild() {
        this.legend.replaceChildren();this.charts.replaceChildren();this.lines.clear();
        this.legend.hidden=!this.rows.length;
        const title=document.createElement('legend');title.textContent='Series';this.legend.append(title);
        for(const row of this.rows){
            const name=row.expression, label=document.createElement('label'), check=document.createElement('input');
            check.type='checkbox';check.checked=!this.hidden.has(name);
            check.onchange=()=>{if(check.checked)this.hidden.delete(name);else this.hidden.add(name);this.paint();};
            label.append(check,document.createTextNode(name));this.legend.append(label);
            const section=document.createElement('section'), heading=document.createElement('h3');
            heading.textContent=name+(row.unit?' ('+row.unit+')':'');
            const unit=document.createElement('button');unit.textContent='Unit';unit.onclick=()=>this.action('unit',name);
            const canvas=document.createElement('canvas'), stats=document.createElement('div'), cursor=document.createElement('output');
            stats.className='chart-stats';
            const values=['Min','Max','Mean','Samples'].map(label=>{
                const cell=document.createElement('span'), number=document.createElement('b');
                cell.append(document.createTextNode(label+' '),number);stats.append(cell);return number;
            });
            canvas.width=760;canvas.height=154;canvas.setAttribute('aria-label',heading.textContent);
            const header=document.createElement('header');
            header.append(heading,unit);section.append(header,canvas,stats,cursor);this.charts.append(section);
            function describe(point,latest) {
                cursor.textContent=point?((point.time-latest)/1000).toFixed(3)+' s · '+(point.values[name]??'—')+' · '+point.state:'';
            }
            canvas.tabIndex=0;
            canvas.setAttribute('aria-label',heading.textContent+'. Left and right arrows inspect samples.');
            let selectedTime;
            canvas.onkeydown=e=>{
                if(!['ArrowLeft','ArrowRight'].includes(e.key)) return;
                e.preventDefault();
                const points=this.window();
                if(!points.length) return;
                let i=selectedTime===undefined?points.length-1:points.findIndex(point=>point.time>=selectedTime);
                if(i<0) i=points.length-1;
                if(selectedTime!==undefined) i=Math.max(0,Math.min(points.length-1,i+(e.key==='ArrowRight'?1:-1)));
                selectedTime=points[i].time;describe(points[i],this.latest());
            };
            canvas.onblur=()=>{selectedTime=undefined;cursor.textContent='';};
            canvas.onpointermove=e=>{
                const points=this.window(), bounds=canvas.getBoundingClientRect();
                const x=(e.clientX-bounds.left)/bounds.width*canvas.width;
                const time=this.last()-this.span+Math.max(0,Math.min(1,(x-64)/(canvas.width-74)))*this.span;
                let closest;
                for(const point of points) if(!closest||Math.abs(time-point.time)<Math.abs(time-closest.time)) closest=point;
                describe(closest,this.latest());
            };
            canvas.onpointerleave=()=>{cursor.textContent='';};
            this.lines.set(name,{section,canvas,values});
        }
    }
    window() {
        const end=this.last();
        return this.source().filter(s=>s.time<=end && s.time>=end-this.span);
    }
    paint() {
        const points=this.window(), end=this.last(), start=end-this.span;
        const styles=getComputedStyle(document.body);
        for(const [name,line] of this.lines) {
            line.section.hidden=this.hidden.has(name);
            if(line.section.hidden) continue;
            const ctx=line.canvas.getContext('2d');
            const {width,height}=line.canvas;
            ctx.clearRect(0,0,width,height);
            const values=points.map(p=>p.values[name]).filter(Number.isFinite);
            if(!values.length) {
                line.values.forEach((cell,i)=>{cell.textContent=i===3?'0':'—';});
                continue;
            }
            const min=Math.min(...values),max=Math.max(...values);
            const mean=values.reduce((sum,n)=>sum+n/values.length,0);
            const left=64,right=width-10,top=12,bottom=height-26;
            ctx.strokeStyle=styles.getPropertyValue('--vscode-editorLineNumber-foreground')||styles.color;
            ctx.fillStyle=styles.color;ctx.font='12px monospace';
            ctx.beginPath();ctx.moveTo(left,top);ctx.lineTo(left,bottom);ctx.lineTo(right,bottom);ctx.stroke();
            ctx.fillText(max.toPrecision(4),2,top+8);ctx.fillText(min.toPrecision(4),2,bottom);
            ctx.fillText(((start-this.latest())/1000).toFixed(1)+' s',left,height-5);
            ctx.fillText(((end-this.latest())/1000).toFixed(1)+' s',right-56,height-5);
            ctx.strokeStyle=styles.getPropertyValue('--vscode-charts-blue').trim()||styles.color;
            ctx.lineWidth=1.5;
            ctx.beginPath();let gap=true;
            for(const p of points) {
                const n=p.values[name]; if(!Number.isFinite(n)) {gap=true;continue;}
                const x=left+(p.time-start)/this.span*(right-left);
                const fraction=max===min ? 0.5 : (n-min)/(max-min);
                const y=bottom-fraction*(bottom-top);
                if(gap||p.gap||p.state==='HALTED') ctx.moveTo(x,y); else ctx.lineTo(x,y);
                if(gap||p.gap||p.state==='HALTED') ctx.fillRect(x-1,y-1,2,2);
                gap=p.state==='HALTED';
            }
            ctx.stroke();
            [min,max,Number(mean.toPrecision(6)),values.length].forEach((value,i)=>{line.values[i].textContent=value;});
        }
    }
}
