import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {validate,resize,move,migrate,deploymentIssues} from '../../editor/layout.mjs';
const catalog=JSON.parse(readFileSync(new URL('../../editor/catalog.json',import.meta.url))).types;
const doc=()=>({version:2,home:'room',pages:[{id:'room',title:'Room',grid:9,tiles:Array(9).fill(null)}],screensaver:{mode:'none',timeoutSeconds:60}});
test('all nine positions are user-owned and none is a valid screensaver',()=>{
 const d=doc();d.pages[0].tiles[8]={type:'default_switch',label:'Lamp',entity:'switch.lamp'};
 assert.deepEqual(validate(d,catalog),d);
});
test('six-tile conversion never silently discards a control',()=>{
 const d=doc();d.pages[0].tiles[8]={type:'sensor',label:'Temperature',entity:'sensor.temp'};
 assert.throws(()=>resize(d.pages[0],6),/Move or remove/);
 const p=move(d.pages[0],8,1);assert.equal(resize(p,6).tiles[1].entity,'sensor.temp');assert.equal(d.pages[0].tiles[8].entity,'sensor.temp');
});
test('typed tiles reject mismatched entities and broken submenus',()=>{
 const d=doc();d.pages[0].tiles[0]={type:'light_brightness',label:'Light',entity:'lock.door'};
 assert.throws(()=>validate(d,catalog),/matching/);
 d.pages[0].tiles[0]={type:'subpage',label:'Missing',page:'missing'};assert.throws(()=>validate(d,catalog),/another existing/);
});
test('legacy import preserves entity order without mutating input',()=>{
 const old=[{title:'Room',tiles:[{label:'Lamp',entity:'light.lamp'}]}];const saved=JSON.stringify(old);
 const d=migrate(old);assert.equal(d.pages[0].tiles[0].entity,'light.lamp');assert.equal(JSON.stringify(old),saved);validate(d,catalog);
});
test('draft cannot be sent to old firmware or unsupported tile renderer',()=>{
 const d=doc();d.pages[0].tiles[0]={type:'climate',label:'Heat',entity:'climate.room'};
 assert.equal(deploymentIssues(d,{layoutVersion:1,tileTypes:[]}).length,2);
 assert.equal(deploymentIssues(d,{layoutVersion:2,tileTypes:['climate']}).length,0);
});
test('unknown format, bad bounds and unsafe icons are rejected',()=>{
 for(const change of [d=>d.version=3,d=>d.pages[0].grid=7,d=>d.screensaver.timeoutSeconds=0,d=>d.screensaver.mode='required']){
  const d=doc();change(d);assert.throws(()=>validate(d,catalog));
 }
});
test('untrusted options and icons cannot bypass the catalog',()=>{
 const d=doc();const tile={type:'default_switch',label:'Lamp',entity:'switch.lamp'};d.pages[0].tiles[0]=tile;
 for(const icon of ['<svg>', 'mdi:../secret', 1]) {tile.icon=icon;assert.throws(()=>validate(d,catalog),/icon/);}
 delete tile.icon;
 for(const options of [{unknown:'x'},{large_numbers:'true'},{confirm:'not-a-choice'}]) {tile.options=options;assert.throws(()=>validate(d,catalog));}
 tile.options={large_numbers:true};validate(d,catalog);
});
test('migration retains navigation to every legacy page',()=>{
 const d=migrate(['One','Two','Three'].map(title=>({title,tiles:[]})));
 validate(d,catalog);
 let page=d.pages[0];const visited=new Set();
 for(let i=0;i<3;i++){visited.add(page.id);page=d.pages.find(p=>p.id===page.tiles[8].page);}
 assert.equal(visited.size,3);assert.equal(page.id,d.home);
});
