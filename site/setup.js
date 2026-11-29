const $ = (id) => document.getElementById(id);
const confirm = $('board-confirm');
let firmwareReady = false;
let installerReady = false;
function updateInstaller() {
  $('installer').hidden = !(firmwareReady && installerReady && confirm.checked);
}
confirm.addEventListener('change', updateInstaller);
async function loadInstaller() {
  try {
    const response = await fetch('firmware/manifest.json', {cache: 'no-store'});
    if (!response.ok) throw new Error('unpublished');
    const manifest = await response.json();
    if (manifest.builds?.length !== 1 || manifest.builds[0].chipFamily !== 'ESP32-S3' ||
        manifest.builds[0].parts?.[0]?.path !== 'firmware.factory.bin' || manifest.builds[0].parts[0].offset !== 0) throw new Error('manifest');
    firmwareReady = true;
    $('downloads').hidden = false;
    if (!window.isSecureContext) {
      $('install-status').textContent = 'USB installation requires HTTPS or localhost. Open the hosted installer or run a local preview.';
      return;
    }
    if (!('serial' in navigator)) {
      $('install-status').textContent = 'This browser does not provide Web Serial. Open this page in desktop Chrome or Edge to install over USB.';
      return;
    }
    await import('https://unpkg.com/esp-web-tools@10.1.1/dist/web/install-button.js?module');
    await customElements.whenDefined('esp-web-install-button');
    installerReady = true;
    $('install-status').textContent = `${manifest.version} · Experimental firmware ready. Confirm your board above to enable installation.`;
    updateInstaller();
  } catch (error) {
    $('install-status').textContent = firmwareReady
      ? 'Firmware is available, but the USB installer could not load. Check your connection and reload the page.'
      : 'The flashable firmware bundle has not been published here yet. You can follow the setup guide below or build from source.';
  }
}
$('action-id').addEventListener('input', () => {
  const action = $('action-id').value.trim().replace(/^esphome\./, '');
  const valid = /^[a-z0-9_]+_companion_view$/.test(action) && action.length <= 160;
  $('pair-values').hidden = !valid;
  $('pair-status').textContent = valid ? 'Copy these into ESP32 Companion on your Android kiosk.' : ($('action-id').value ? 'Paste an action ID ending in _companion_view, optionally beginning with esphome.' : '');
  $('view-value').value = valid ? action : '';
  $('level-value').value = valid ? action.replace(/_companion_view$/, '_companion_level') : '';
});
for (const button of document.querySelectorAll('[data-copy]')) button.addEventListener('click', async () => {
  const input = $(button.dataset.copy);
  try { await navigator.clipboard.writeText(input.value); $('pair-status').textContent = 'Copied.'; }
  catch { input.focus(); input.select(); $('pair-status').textContent = 'Select and copy the highlighted action manually.'; }
});
loadInstaller();

fetch('plugin/esp32-companion.zip', {method: 'HEAD'}).then(response => {
  if (!response.ok) return;
  $('plugin-download').hidden = false;
  $('plugin-direct-help').hidden = false;
  $('plugin-fallback').hidden = true;
}).catch(() => {});
