// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
import {validate,resize,move,migrate,deploymentIssues} from './layout.mjs';
const $=id=>document.getElementById(id);
const catalog=(await (await fetch('catalog.json')).json()).types;
let doc={version:2,home:'room',pages:[{id:'room',title:'Room',grid:9,tiles:Array(9).fill(null)}],screensaver:{mode:'none',timeoutSeconds:60}};
let token="",revision=0,capabilities=null,deviceReady=false;
let current=0,selected=-1,moving=-1,dragging=-1,dirty=false;
const clone=x=>JSON.parse(JSON.stringify(x));
const page=()=>doc.pages[current];
const type=id=>catalog.find(x=>x.id===id);
const symbols={default_switch:'⏻',light_brightness:'☼',sensor:'23°',climate:'♨',media:'♫',subpage:'▣',calendar:'12:34',presence:'◉',door_window:'◫',weather:'☀',timer:'◷',screensaver:'◴',slider:'☷',action:'▶'};
function notice(message,error=false){$('notice').textContent=message;$('notice').classList.toggle('error',error);}
function changed(){dirty=true;notice(token?'Unsaved changes · Apply to update your screen.':'Unsaved draft · Connect to your Dot to apply.');}
function option(parent,value,label){const e=document.createElement('option');e.value=value;e.textContent=label;parent.append(e);}
for(const t of catalog)option($('type'),t.id,t.label);
function render(){
 $('apply').disabled=!token||!deviceReady;
 $('pages').replaceChildren();doc.pages.forEach((p,i)=>option($('pages'),i,p.title+(p.id===doc.home?' · Home':'')));$('pages').value=current;
 $('grid').value=page().grid;$('page-title').value=page().title;$('addpage').disabled=doc.pages.length>=3;$('deletepage').disabled=doc.pages.length<=1;
 $('saver').value=doc.screensaver.mode;$('timeout').value=doc.screensaver.timeoutSeconds;$('timeout').disabled=doc.screensaver.mode==='none';
 const screen=$('screen');screen.classList.toggle('six',page().grid===6);screen.replaceChildren();
 page().tiles.forEach((tile,i)=>{
  const b=document.createElement('button');b.className='tile'+(!tile?' empty':'')+(selected===i?' selected':'');b.type='button';b.setAttribute('aria-label',`Position ${i+1}: ${tile?.label || 'Add tile'}`);b.draggable=!!tile;
  if(tile){b.style.background=tile.color || (['sensor','presence','door_window'].includes(tile.type)?'#212121':'#313131');
   const symbol=document.createElement('span');symbol.className='symbol';symbol.textContent=symbols[tile.type] || '◇';
   const name=document.createElement('span');name.className='tile-label';name.textContent=tile.label;b.append(symbol,name);
  }else b.textContent='+';
  const slot=document.createElement('span');slot.className='slot';slot.textContent=i+1;b.append(slot);
  b.onclick=()=>{if(moving>=0){doc.pages[current]=move(page(),moving,i);moving=-1;changed();select(i);}else select(i);};
  b.ondragstart=e=>{dragging=i;e.dataTransfer.effectAllowed='move';e.dataTransfer.setData('text/plain',String(i));};
  b.ondragover=e=>{if(dragging>=0){e.preventDefault();b.classList.add('dragover');}};
  b.ondragleave=()=>b.classList.remove('dragover');
  b.ondrop=e=>{e.preventDefault();if(dragging>=0){doc.pages[current]=move(page(),dragging,i);dragging=-1;changed();select(i);}};
  b.ondragend=()=>{dragging=-1;document.querySelectorAll('.dragover').forEach(x=>x.classList.remove('dragover'));};screen.append(b);
 });
 $('tile-form').hidden=selected<0;$('empty').hidden=selected>=0;$('position').textContent=selected<0?'':`POSITION ${selected+1}`;
}
function select(i){selected=i;const t=page().tiles[i] || {type:'default_switch',label:'',entity:'',icon:'Auto'};
 $('type').value=t.type;$('label').value=t.label;$('entity').value=t.entity || '';$('icon').value=t.icon || 'Auto';$('color').value=t.color || '#313131';$('active-color').value=t.activeColor || '#ff8c00';
 fields(t);render();}
function fields(t={}){
 const c=type($('type').value);const domains=token?(capabilities.tileDomains?.[c.id] || '').split('|').filter(Boolean):c.domains;$('entity-wrap').hidden=!c.domains.length;$('domains').textContent=domains.length?'Compatible: '+domains.join(', '):'';
 $('target-wrap').hidden=c.id!=='subpage';$('target').replaceChildren();for(const p of doc.pages)if(p.id!==page().id)option($('target'),p.id,p.title);if(t.page)$('target').value=t.page;
 $('type-help').textContent=c.id==='internal'?'Internal relay controls require compatible hardware.':c.id==='subpage'?'Open another page of controls.':'Choose the display and behavior for this tile.';
 $('options').replaceChildren();
 $('icon').disabled=!!token;
 if(token)$('icon').value='Auto';
 for(const source of c.options){
  if(token&&!(capabilities.tileOptions?.[c.id] || []).includes(source.name))continue;
  const o=token&&c.id==='media'?{...source,values:['cover_art','control_modal','now_playing'],defaultValue:'cover_art'}:source;
  // Display declared options without fabricating unsupported control behavior.
  const l=document.createElement('label');l.textContent=o.label || o.name;let e;
  if(o.kind==='choice'){e=document.createElement('select');for(const v of o.values || [])option(e,v,token&&c.id==='media'?({'cover_art':'Album artwork','control_modal':'Playback controls','now_playing':'Status (read only)'}[v] || v):(v || 'Default'));e.value=t.options?.[o.name] ?? o.defaultValue ?? '';}
  else{e=document.createElement('input');e.type=o.kind==='flag'?'checkbox':o.kind==='number'?'number':'text';if(e.type==='checkbox')e.checked=!!t.options?.[o.name];else e.value=t.options?.[o.name] ?? o.defaultValue ?? '';}
  if(o.defaultValueByMode&&!t.options?.[o.name])e.value=o.defaultValueByMode[t.options?.confirmation_mode] || o.defaultValue || '';
  if(o.name==='confirm_message')e.maxLength=64;if(o.name==='confirm_yes'||o.name==='confirm_no')e.maxLength=16;
  e.dataset.option=o.name;l.append(e);$('options').append(l);
 }
 const mode=$('options').querySelector('[data-option="confirmation_mode"]');
 const message=$('options').querySelector('[data-option="confirm_message"]');
 if(mode&&message)mode.onchange=()=>{const spec=c.options.find(o=>o.name==='confirm_message');if(Object.values(spec.defaultValueByMode || {}).includes(message.value)||message.value===spec.defaultValue)message.value=spec.defaultValueByMode?.[mode.value] || spec.defaultValue || '';};
}
$('type').onchange=()=>fields();
$('tile-form').onsubmit=e=>{e.preventDefault();try{
 const c=type($('type').value);const t={type:c.id,label:$('label').value.trim(),icon:$('icon').value.trim() || 'Auto',color:$('color').value,activeColor:$('active-color').value};
 if(c.domains.length)t.entity=$('entity').value.trim();if(c.id==='subpage')t.page=$('target').value;
 const options={};for(const input of $('options').querySelectorAll('[data-option]')){const v=input.type==='checkbox'?input.checked:input.value;if(v!==''&&v!==false)options[input.dataset.option]=input.type==='number'?Number(v):v;}if(Object.keys(options).length)t.options=options;
 const next=clone(doc);next.pages[current].tiles[selected]=t;doc=validate(next,catalog);changed();render();
 }catch(error){notice(error.message,true);}};
$('cancel').onclick=()=>{selected=-1;moving=-1;render();};
$('remove').onclick=()=>{page().tiles[selected]=null;selected=-1;changed();render();};
$('move').onclick=()=>{if(!page().tiles[selected]){notice('Save this tile before moving it.',true);return;}moving=selected;notice('Choose a destination on the screen. The two positions will swap.');};
$('pages').onchange=()=>{current=Number($('pages').value);selected=-1;moving=-1;render();};
$('grid').onchange=()=>{try{doc.pages[current]=resize(page(),Number($('grid').value));selected=-1;changed();render();}catch(e){notice(e.message,true);$('grid').value=page().grid;}};
$('page-title').onchange=()=>{try{const next=clone(doc);next.pages[current].title=$('page-title').value.trim();doc=validate(next,catalog);changed();render();}catch(e){notice(e.message,true);}};
$('home').onclick=()=>{doc.home=page().id;changed();render();};
$('addpage').onclick=()=>{if(doc.pages.length>=3)return;let n=1;while(doc.pages.some(p=>p.id==='page'+n))n++;doc.pages.push({id:'page'+n,title:'Page '+n,grid:page().grid,tiles:Array(page().grid).fill(null)});current=doc.pages.length-1;selected=-1;changed();render();};
$('deletepage').onclick=()=>{if(doc.pages.length<=1)return;const id=page().id;if(doc.pages.some(p=>p.tiles.some(t=>t?.type==='subpage'&&t.page===id))){notice('Remove submenu links to this page before deleting it.',true);return;}if(!confirm('Delete this page from the draft?'))return;doc.pages.splice(current,1);current=0;selected=-1;if(doc.home===id)doc.home=page().id;changed();render();};
$('saver').onchange=()=>{doc.screensaver.mode=$('saver').value;changed();render();};
$('timeout').onchange=()=>{try{const next=clone(doc);next.screensaver.timeoutSeconds=Number($('timeout').value);doc=validate(next,catalog);changed();}catch(e){notice(e.message,true);}};
$('export').onclick=()=>{try{const clean=validate(doc,catalog);const blob=new Blob([JSON.stringify(clean,null,2)+'\n'],{type:'application/json'});const url=URL.createObjectURL(blob);const a=document.createElement('a');a.href=url;a.download='sidecar-layout.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);notice('Layout exported. This does not change the physical screen.');}catch(e){notice(e.message,true);}};
$('import').onclick=()=>$('file').click();$('file').onchange=async()=>{try{const f=$('file').files[0];if(!f)return;if(f.size>32768)throw Error('Layout file is too large.');const next=validate(JSON.parse(await f.text()),catalog);if(dirty&&!confirm('Replace your unsaved draft?'))return;doc=next;current=doc.pages.findIndex(p=>p.id===doc.home);selected=-1;dirty=true;render();notice('Layout imported into the editor draft · Apply to update your screen.');}catch(e){notice(e.message,true);}finally{$('file').value='';}};
window.addEventListener('beforeunload',e=>{if(dirty){e.preventDefault();e.returnValue='';}});
render();

async function api(path,method='GET',data){
 const headers={};if(token)headers.Authorization='Bearer '+token;if(data)headers['Content-Type']='application/json';
 const response=await fetch('/api/'+path,{method,headers,body:data?JSON.stringify(data):undefined});
 const result=await response.json();if(!response.ok||result.error)throw Error(result.error || 'Connection failed');return result;
}
function connected(result){
 revision=result.revision;capabilities=result.capabilities;deviceReady=result.ready;
 for(const o of $('type').options)o.disabled=!capabilities.tileTypes.includes(o.value);
}
$('login').onsubmit=async e=>{e.preventDefault();try{
 const login=await api('login','POST',{password:$('password').value});$('password').value='';token=login.token;if(!token)throw Error('Sign in failed');
 const result=await api('layout');connected(result);
 doc=validate(result.layout || migrate(result.legacyPages,result.musicPlayer),catalog);current=doc.pages.findIndex(p=>p.id===doc.home);selected=-1;dirty=false;
 $('login').hidden=true;render();notice(deviceReady?'Connected · Edit a tile, then Apply to update your screen.':'Connected to Dot · Waiting for updated panel firmware.');
 try{const list=await api('entities');const items=Array.isArray(list)?list:(list.entities || list.items || []);$('entities').replaceChildren();for(const item of items){const id=item.entity_id || item.id || item.value;if(typeof id==='string')option($('entities'),id,item.name || item.friendly_name || id);}}catch(error){notice('Connected. Entity picker unavailable; enter an entity ID.');}
 }catch(error){token='';notice(error.message,true);render();}};
$('apply').onclick=async()=>{try{
 const clean=validate(doc,catalog);const issues=deploymentIssues(clean,capabilities);if(issues.length)throw Error(issues.join(' '));
 $('apply').disabled=true;const result=await api('layout','PUT',{revision,layout:clean});connected(result);dirty=false;notice('Saved to Dot · Waiting for the panel to confirm the layout.');
 for(let n=0;n<15;n++){await new Promise(resolve=>setTimeout(resolve,1000));const state=await api('layout');if(state.revision!==revision)throw Error('Another session changed the layout. Reload before editing.');connected(state);if(deviceReady){notice('Applied · Panel confirmed the saved layout.');render();return;}}
 notice('Saved to Dot, but the panel has not confirmed yet. Check its connection.',true);render();
 }catch(error){notice(error.message,true);render();}};
