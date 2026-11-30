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
    if (manifest.ks_sidecar?.kind !== 'standalone' ||
        manifest.ks_sidecar?.board !== 'guition-esp32-s3-4848s040' ||
        manifest.ks_sidecar?.protocol !== 1 || manifest.ks_sidecar?.first_install_only !== true ||
        manifest.builds?.length !== 1 || manifest.builds[0].chipFamily !== 'ESP32-S3' ||
        manifest.builds[0].parts?.length !== 1 || manifest.builds[0].parts?.[0]?.path !== 'firmware.factory.bin' || manifest.builds[0].parts[0].offset !== 0) throw new Error('manifest');
    if (manifest.ks_sidecar.signed_application !== undefined &&
        (manifest.ks_sidecar.signed_application !== true || manifest.ks_sidecar.requires_full_erase !== true || manifest.new_install_prompt_erase !== true)) throw new Error('signed manifest');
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
loadInstaller();

fetch('plugin/esp32-companion.zip', {method: 'HEAD'}).then(response => {
  if (!response.ok) return;
  $('plugin-download').hidden = false;
  $('plugin-direct-help').hidden = false;
  $('plugin-fallback').hidden = true;
}).catch(() => {});
