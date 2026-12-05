// Tests the page's gating with a simulated USB component; never flashes hardware.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync('site/setup.js', 'utf8').replace(
  "import('https://unpkg.com/esp-web-tools@10.1.1/dist/web/install-button.js?module')",
  'loadUsbComponent()');
const valid = {version:'test',new_install_prompt_erase:true,ks_sidecar:{kind:'standalone',board:'guition-esp32-s3-4848s040',protocol:1,first_install_only:true,signed_application:true,requires_full_erase:true},builds:[{chipFamily:'ESP32-S3',parts:[{path:'firmware.factory.bin',offset:0}]}]};
async function run(manifest,secure=true,serial=true) {
  let imports=0;
  const elements=new Map();
  const document={getElementById(id){if(!elements.has(id))elements.set(id,{hidden:true,checked:false,textContent:'',addEventListener(type,fn){this[type]=fn;}});return elements.get(id);}};
  document.getElementById('installer'); // Present and hidden in index.html before JS runs.
  const context={document,window:{isSecureContext:secure},navigator:serial?{serial:{}}:{},
    fetch:async path=>({ok:path==='firmware/manifest.json'&&manifest!==null,json:async()=>manifest}),
    customElements:{whenDefined:async()=>{}},loadUsbComponent:async()=>{imports++;}};
  vm.runInNewContext(source,context);
  await new Promise(resolve=>setImmediate(resolve));
  assert.equal(elements.get('installer').hidden,true);
  const confirm=elements.get('board-confirm');confirm.checked=true;confirm.change();
  return {imports,elements,confirm};
}
(async()=>{
  const good=await run(valid);assert.equal(good.imports,1);assert.equal(good.elements.get('installer').hidden,false);
  good.confirm.checked=false;good.confirm.change();assert.equal(good.elements.get('installer').hidden,true);
  for(const change of [m=>m.new_install_prompt_erase=false,m=>m.ks_sidecar.requires_full_erase=false,m=>m.ks_sidecar.signed_application='true',m=>m.ks_sidecar.board='other',m=>m.builds[0].parts[0].path='firmware.ota.bin',m=>m.builds[0].parts.push({path:'extra.bin',offset:1})]){
    const bad=structuredClone(valid);change(bad);const result=await run(bad);assert.equal(result.imports,0);assert.equal(result.elements.get('installer').hidden,true);
  }
  for(const args of [[null],[valid,false,true],[valid,true,false]]){
    const result=await run(...args);assert.equal(result.imports,0);assert.equal(result.elements.get('installer').hidden,true);
  }
  console.log('Installer manifest, browser and confirmation gates passed (simulated USB).');
})().catch(error=>{console.error(error);process.exitCode=1;});
