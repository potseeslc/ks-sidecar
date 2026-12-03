#!/usr/bin/env python3
"""Stage the guide; optionally add a locally built panel and dependency notices.

No network requests, flashing, credentials or publishing. Output is disposable.
"""
import argparse
import hashlib
import json
import re
from pathlib import Path
import shutil
import zipfile

ROOT = Path(__file__).resolve().parents[1]

def notice_candidate(component, relative):
    """Include known notice-bearing headers as well as conventionally named files."""
    path = Path(relative)
    name = path.name.lower()
    if any(x in name for x in ('license', 'licence', 'copying', 'notice', 'copyright')) or name == 'ofl.txt':
        return True
    # Processor-specific headers and shared Xtensa sources carry embedded
    # Cadence/Tensilica notices without conventionally named license files.
    return (component == 'esp-idf'
            and (path.as_posix().startswith('components/xtensa/include/')
                 or path.parent.as_posix() == 'components/xtensa/esp32s3/include/xtensa/config'
                 or path.parent.as_posix() == 'components/xtensa')
            and path.suffix in ('.h', '.c', '.S'))


def runtime_notice_roots(project):
    """Use notices shipped with this build's compiler, not a host-global GCC."""
    compiler = Path(project.get('c_compiler', ''))
    if not compiler.is_absolute() or not compiler.is_file():
        raise ValueError('Build compiler unavailable; cannot collect runtime notices')
    licenses = compiler.parent.parent / 'share/licenses'
    required = {'gcc': ('COPYING3', 'COPYING.RUNTIME'),
                'newlib': ('COPYING.NEWLIB', 'COPYING.LIBGLOSS')}
    roots = {}
    for name, files in required.items():
        root = licenses / name
        if any(not (root / file).is_file() or not (root / file).stat().st_size for file in files):
            raise ValueError('Missing compiler runtime notices: ' + name)
        roots['toolchain-' + name] = root
    return roots

def standalone_build(build):
    project = json.loads((build / 'project_description.json').read_text())
    if project.get('target') != 'esp32s3' or project.get('project_name') != 'espcontrol-4848s040':
        raise ValueError('Wrong panel build')
    generated = (build.parent / 'src/main.cpp').read_text()
    if 'sidecar_runtime::SidecarRuntime' not in generated or 'sidecar_server::SidecarServer' not in generated:
        raise ValueError('Legacy ESPControl builds cannot be staged as standalone Sidecar')
    sdkconfig = (build.parent / 'sdkconfig.espcontrol-4848s040').read_text()
    if 'CONFIG_SECURE_SIGNED_APPS_NO_SECURE_BOOT=y' in sdkconfig:
        raise ValueError('Signed-update development builds require a separate verified bootstrap installer')
    return project


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--firmware-build', type=Path)
    parser.add_argument('--esphome-license', type=Path)
    parser.add_argument('--plugin-zip', type=Path)
    parser.add_argument('--signed-app', type=Path, help='Signed application with adjacent metadata; requires verification key')
    parser.add_argument('--verification-key', type=Path, help='RSA-3072 public key for signed first installation')
    args = parser.parse_args()
    if bool(args.signed_app) != bool(args.verification_key) or (args.signed_app and not args.firmware_build):
        parser.error('--signed-app and --verification-key require each other and --firmware-build')
    out = args.output.resolve()
    if out.exists():
        raise SystemExit('Output already exists; choose a new staging directory.')
    shutil.copytree(ROOT / 'site', out)
    if args.plugin_zip:
        package = args.plugin_zip
        expected = package.with_suffix('.zip.sha256').read_text().split()[0]
        if hashlib.sha256(package.read_bytes()).hexdigest() != expected:
            raise SystemExit('Plugin checksum mismatch')
        with zipfile.ZipFile(package) as z:
            manifest = json.loads(z.read('kiosk-satellite-plugin.json'))
            if manifest['id'] != 'esp32-companion':
                raise SystemExit('Wrong plugin package')
        (out/'plugin').mkdir()
        shutil.copyfile(package,out/'plugin/esp32-companion.zip')
        (out/'plugin/SHA256SUMS.txt').write_text(expected+'  esp32-companion.zip\n')
    if not args.firmware_build:
        print('Guide staged without firmware; installer will show unpublished status.')
        return
    if not args.esphome_license or not args.esphome_license.is_file():
        raise SystemExit('--esphome-license is required when distributing firmware')
    build = args.firmware_build.resolve()
    firmware = out / 'firmware'
    try:
        if args.signed_app:
            from build_signed_factory import stage
            stage(build, args.signed_app, args.verification_key, firmware)
            project = json.loads((build/'project_description.json').read_text())
            # Retain the existing manual OTA download name, but use the verified
            # signed application, never ESPHome's unsigned firmware.ota.bin.
            shutil.copyfile(firmware/'guition-480.signed.bin', firmware/'firmware.ota.bin')
        else:
            project = standalone_build(build)
            firmware.mkdir()
            for name in ['firmware.factory.bin', 'firmware.ota.bin']:
                source = build / name
                if not source.is_file() or source.stat().st_size < 100_000:
                    raise ValueError('Missing or incomplete firmware: ' + name)
                shutil.copyfile(source, firmware / name)
    except (ValueError, OSError) as error:
        raise SystemExit(str(error))
    # Retain upstream license and notice files from the actual dependency trees.
    # Include the entire IDF notice tree because bundled subcomponents differ.
    roots = {'panel': ROOT/'panel', 'sidecar': ROOT/'firmware', 'esp-idf': Path(project['idf_path'])}
    roots.update(runtime_notice_roots(project))
    names=project.get('build_components',[])
    for i,path in enumerate(project['build_component_paths']):
        if not path: continue
        name=names[i] if i<len(names) else Path(path).name
        name=re.sub(r'[^A-Za-z0-9_.-]', '_', name)
        roots[f'component-{i}-{name}']=Path(path)
    generated = ROOT/'firmware/.esphome'
    for name in ['packages','external_components','pio_components']:
        if (generated/name).exists(): roots['upstream-'+name] = generated/name
    seen = {}
    catalog = []
    with zipfile.ZipFile(firmware/'THIRD_PARTY_NOTICES.zip','w',zipfile.ZIP_DEFLATED) as z:
        z.write(ROOT/'panel/LICENSE','ESPControl/LICENSE')
        z.write(ROOT/'panel/NOTICE','ESPControl/NOTICE')
        z.write(args.esphome_license,'ESPHome/LICENSE')
        for label,root in roots.items():
            for path in root.rglob('*'):
                if not path.is_file() or path.is_symlink(): continue
                if label in ('panel', 'sidecar') and '.esphome' in path.parts: continue
                relative=path.relative_to(root).as_posix()
                if not notice_candidate(label, relative): continue
                if path.suffix in ['.pyc','.o','.obj','.bin','.png','.jpg','.a']: continue
                data=path.read_bytes()
                try: data.decode('utf-8')
                except UnicodeDecodeError: continue
                digest=hashlib.sha256(data).hexdigest()
                relative=path.relative_to(root).as_posix()
                archive=seen.get(digest,label+'/'+relative)
                catalog.append({'component':label,'source_relative_path':relative,
                                'sha256':digest,'archive_path':archive})
                if digest in seen: continue
                seen[digest]=archive
                z.writestr(archive,data)
        z.writestr('NOTICE_INDEX.json',json.dumps({'schema':1,'scope':'License candidates from build dependency trees; not a linked-code inventory or legal approval','entries':catalog},indent=2)+'\n')
        z.writestr('SOURCES.txt', 'Panel source: https://github.com/potseeslc/ks-sidecar\nESPControl: https://github.com/jtenniswood/espcontrol/tree/v2.16.1\nESPHome: https://github.com/esphome/esphome/tree/2026.11.1\nESP-IDF: https://github.com/espressif/esp-idf\nSee component license files for additional attribution and terms.\n')
    manifest={'name':'KS Sidecar — Guition 4848S040','version':'standalone-development',
              'new_install_prompt_erase':True,
              'ks_sidecar':{'kind':'standalone','board':'guition-esp32-s3-4848s040','protocol':1,'first_install_only':True},
              'builds':[{'chipFamily':'ESP32-S3','parts':[{'path':'firmware.factory.bin','offset':0}]}]}
    if args.signed_app:
        manifest['version']='signed-standalone-development'
        manifest['ks_sidecar'].update({'signed_application': True, 'requires_full_erase': True})
    (firmware/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')
    files=sorted(p for p in firmware.iterdir() if p.is_file())
    (firmware/'SHA256SUMS.txt').write_text(''.join(hashlib.sha256(p.read_bytes()).hexdigest()+'  '+p.name+'\n' for p in files))
    print(f'Staged installer with firmware and {len(seen)} distinct dependency notices at {out}')

if __name__=='__main__': main()
