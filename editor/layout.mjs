// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Versioned editor document. Never pass an unvalidated document to a device.
export const VERSION = 2;
export const GRIDS = [6, 9];
export const MODES = ['none', 'clock', 'music', 'clock_music'];
const copy = value => JSON.parse(JSON.stringify(value));
const identifier = value => typeof value === 'string' && /^[a-z][a-z0-9_-]{0,31}$/.test(value);
function fail(message) { throw new Error(message); }
function label(value, name) {
  if (typeof value !== 'string' || !value.trim() || [...value].length > 32 || /[\x00-\x1f]/.test(value)) fail(`${name} must contain 1–32 printable characters.`);
}
export function validate(input, catalog) {
  const d = copy(input);
  if (!d || typeof d !== 'object' || Array.isArray(d)) fail('Invalid layout document.');
  if (d.version !== VERSION) fail('Unsupported layout version.');
  if (!Array.isArray(d.pages) || d.pages.length < 1 || d.pages.length > 3) fail('Choose one to three pages.');
  const types = new Map(catalog.map(t => [t.id, t]));
  const ids = new Set();
  for (const page of d.pages) {
    if (!identifier(page.id) || ids.has(page.id)) fail('Page IDs must be unique.');
    ids.add(page.id); label(page.title, 'Page name');
    if (!GRIDS.includes(page.grid)) fail('Choose six or nine tiles.');
    if (!Array.isArray(page.tiles) || page.tiles.length !== page.grid) fail('The tile positions must match the grid.');
    for (const tile of page.tiles) {
      if (tile === null) continue;
      if (!tile || typeof tile !== 'object') fail('Invalid tile.');
      const type = types.get(tile.type);
      if (!type) fail('Choose a known tile type.');
      label(tile.label, 'Tile label');
      if (type.domains.length && (!/^[a-z_]+\.[a-z0-9_]+$/.test(tile.entity || '') || !type.domains.includes(tile.entity.split('.')[0]))) fail(`${type.label} needs a matching Home Assistant entity.`);
      if (tile.type === 'subpage' && !identifier(tile.page)) fail('Choose a submenu page.');
      if (tile.icon !== undefined && (typeof tile.icon !== 'string' || !/^(Auto|mdi:[a-z0-9-]{1,80})$/.test(tile.icon))) fail('Choose Auto or an mdi icon name.');
      for (const key of ['color', 'activeColor']) if (tile[key] !== undefined && !/^#[a-fA-F0-9]{6}$/.test(tile[key])) fail('Use a six-digit hex color.');
      if (tile.options !== undefined && (typeof tile.options !== 'object' || tile.options === null || Array.isArray(tile.options) || JSON.stringify(tile.options).length > 2048)) fail('Invalid tile options.');
      const definitions = new Map(type.options.map(option => [option.name, option]));
      for (const [name, value] of Object.entries(tile.options || {})) {
        const option = definitions.get(name);
        if (!option) fail('Unknown tile option.');
        if (option.kind === 'flag' && typeof value !== 'boolean') fail('Invalid flag option.');
        if (option.kind === 'choice' && !option.values.includes(value)) fail('Invalid choice option.');
        if (option.kind === 'text' && (typeof value !== 'string' || value.length > 1024 || /[\x00-\x1f]/.test(value))) fail('Invalid text option.');
        if (option.kind === 'number' && (typeof value !== 'number' || !Number.isFinite(value) || value < (option.min ?? -Infinity) || value > (option.max ?? Infinity) || (option.step === 1 && !Number.isInteger(value)))) fail('Invalid numeric option.');
      }
    }
  }
  if (!ids.has(d.home)) fail('Choose an existing home page.');
  for (const page of d.pages) for (const tile of page.tiles) if (tile?.type === 'subpage' && (!ids.has(tile.page) || tile.page === page.id)) fail('A submenu must point to another existing page.');
  if (!d.screensaver || !MODES.includes(d.screensaver.mode)) fail('Choose a screensaver mode.');
  if (!Number.isInteger(d.screensaver.timeoutSeconds) || d.screensaver.timeoutSeconds < 10 || d.screensaver.timeoutSeconds > 3600) fail('Idle timeout must be 10–3600 seconds.');
  if (new TextEncoder().encode(JSON.stringify(d)).length > 32768) fail('Layout exceeds the device document limit.');
  return d;
}
export function resize(page, grid) {
  if (!GRIDS.includes(grid)) fail('Choose six or nine tiles.');
  if (grid < page.tiles.length && page.tiles.slice(grid).some(Boolean)) fail('Move or remove the last three tiles before switching to six.');
  return {...copy(page), grid, tiles: Array.from({length:grid}, (_, i) => copy(page.tiles[i] ?? null))};
}
export function move(page, from, to) {
  if (![from,to].every(n => Number.isInteger(n) && n >= 0 && n < page.grid)) fail('Invalid tile position.');
  const next = copy(page); [next.tiles[from],next.tiles[to]] = [next.tiles[to],next.tiles[from]]; return next;
}
export function migrate(pages = [], musicPlayer = "") {
  if (!Array.isArray(pages) || pages.length > 3) fail('Invalid legacy pages.');
  const next = (pages.length ? pages : [{title:'Room',tiles:[]}]).map((p,i) => {
    if (!Array.isArray(p.tiles) || p.tiles.length > 6) fail('Invalid legacy tiles.');
    const tiles = p.tiles.map(t => {
      const domain = String(t.entity).split('.')[0];
      const type = ({light:'light_brightness',switch:'default_switch',scene:'action',script:'action',sensor:'sensor',binary_sensor:'presence',media_player:'media'})[domain];
      if (!type) fail('Unsupported legacy entity.');
      return {type, label:t.label || 'Device', entity:t.entity, icon:'Auto',...(type==='media'?{options:{media_mode:'now_playing'}}:{})};
    });
    while(tiles.length<6) tiles.push(null);
    // Migration retains existing navigation as ordinary, removable tiles.
    const media = label => musicPlayer ? {type:'media',label,entity:musicPlayer,icon:'Auto',options:{media_mode:label==='Playback'?'control_modal':'cover_art'}} : null;
    tiles.push(media('Music'), media('Playback'), null);
    return {id:`page${i+1}`,title:p.title || 'Room',grid:9,tiles};
  });
  // A circular submenu link keeps every legacy page reachable without reserving slots.
  if (next.length > 1) next.forEach((page, index) => {
    const target = next[(index + 1) % next.length];
    page.tiles[8] = {type:'subpage',label:target.title,page:target.id,icon:'Auto'};
  });
  return {version:VERSION,home:next[0].id,pages:next,screensaver:{mode:'clock_music',timeoutSeconds:60}};
}
export function deploymentIssues(doc, capabilities) {
  // Catalog parity is not proof of firmware support. Fail closed until advertised.
  const issues=[];const supported=new Set(capabilities?.tileTypes || []);
  if(capabilities?.layoutVersion!==VERSION)issues.push('The connected firmware does not support layout version 2.');
  for(const p of doc.pages)for(const t of p.tiles)if(t&&!supported.has(t.type))issues.push(`${t.label}: ${t.type} is not supported by the connected firmware.`);
  for(const p of doc.pages)for(const t of p.tiles)if(t){
    const domains=capabilities?.tileDomains?.[t.type];if(domains&&!(domains.split('|').includes(String(t.entity).split('.')[0])))issues.push(`${t.label}: this entity domain is not supported yet.`);
    if(capabilities?.tileOptions)for(const option of Object.keys(t.options || {}))if(!(capabilities.tileOptions[t.type] || []).includes(option))issues.push(`${t.label}: ${option} is not supported by the connected panel.`);
  }
  return [...new Set(issues)];
}
