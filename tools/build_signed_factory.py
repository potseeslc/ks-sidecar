#!/usr/bin/env python3
"""Stage a first-install signed factory image. Never connect to or flash a panel.

Run in the pinned ESPHome Python environment. This is a destructive-first-install
bundle, NOT an update or a backup. Publisher provenance remains a separate gate.
"""
import argparse
import hashlib
import json
from pathlib import Path
import struct
import subprocess
import sys
import tempfile
from bootstrap_layout import EXPECTED


def validate_layout(table):
    entries=[];cursor=0
    while cursor+32<=len(table):
        magic,typ,sub,offset,size,label,flags=struct.unpack('<HBBII16sI',table[cursor:cursor+32])
        if magic!=0x50aa:break
        if flags:raise ValueError('Unexpected partition flags')
        entries.append((label.rstrip(b'\0').decode('ascii'),typ,sub,offset,size));cursor+=32
    if entries!=EXPECTED:raise ValueError('Unsupported partition layout')
    if table[cursor:cursor+16]!=b'\xeb\xeb'+b'\xff'*14 or table[cursor+16:cursor+32]!=hashlib.md5(table[:cursor]).digest():
        raise ValueError('Partition table MD5 mismatch')
    if len(table) not in (3072,4096) or any(x!=255 for x in table[cursor+32:]):
        raise ValueError('Unexpected partition table tail')


def validate_build(build):
    project=json.loads((build/'project_description.json').read_text())
    if project.get('target')!='esp32s3' or project.get('project_name')!='espcontrol-4848s040':raise ValueError('Wrong board build')
    main=(build.parent/'src/main.cpp').read_text()
    for component in ('sidecar_runtime::SidecarRuntime','sidecar_server::SidecarServer','sidecar_update::'):
        if component not in main:raise ValueError('Missing standalone signed-update component')
    config=set((build.parent/'sdkconfig.espcontrol-4848s040').read_text().splitlines())
    for option in ('CONFIG_BOOTLOADER_APP_ROLLBACK_ENABLE=y','CONFIG_SECURE_SIGNED_APPS_NO_SECURE_BOOT=y','CONFIG_SECURE_SIGNED_APPS_RSA_SCHEME=y'):
        if option not in config:raise ValueError('Missing signed-update/rollback configuration')
    if 'CONFIG_SECURE_BOOT=y' in config or 'CONFIG_SECURE_FLASH_ENC_ENABLED=y' in config:raise ValueError('Hardware security provisioning is outside this installer')
    table=(build/'partition_table/partition-table.bin').read_bytes();validate_layout(table)
    ota=(build/'ota_data_initial.bin').read_bytes()
    if ota!=b'\xff'*8192:raise ValueError('Initial OTA data must be erased, not a device backup')
    boot=(build/'bootloader/bootloader.bin').read_bytes()
    if not 4096<len(boot)<0x8000 or boot[0]!=0xe9 or int.from_bytes(boot[12:14],'little')!=9:raise ValueError('Invalid ESP32-S3 bootloader')
    return boot,table,ota


def stage(build,signed,public_key,output):
    build,signed,public_key,output=map(lambda x:Path(x).resolve(),(build,signed,public_key,output))
    if output.exists():raise ValueError('Choose a new output directory')
    boot,table,ota=validate_build(build)
    app=signed.read_bytes();meta=json.loads(Path(str(signed)+'.json').read_text())
    raw=(build/'espcontrol-4848s040.bin').read_bytes()
    if meta.get('schema')!=1 or meta.get('kind')!='signed-application-only' or meta.get('board')!='guition-esp32-s3-4848s040' or meta.get('scheme')!='espressif-sbv2-rsa3072':raise ValueError('Wrong signed application metadata')
    if meta.get('sha256')!=hashlib.sha256(app).hexdigest() or meta.get('size')!=len(app) or meta.get('source_sha256')!=hashlib.sha256(raw).hexdigest() or app[:len(raw)]!=raw:raise ValueError('Signed application does not match build and metadata')
    if not 100000<len(app)<=0x6f0000 or len(app)%4096:raise ValueError('Signed application size is invalid')
    from cryptography.hazmat.primitives import serialization
    from cryptography.hazmat.primitives.asymmetric import rsa
    key=serialization.load_pem_public_key(public_key.read_bytes())
    if not isinstance(key,rsa.RSAPublicKey) or key.key_size!=3072:raise ValueError('Expected RSA-3072 public verification key')
    fingerprint=hashlib.sha256(key.public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)).hexdigest()
    if fingerprint!=meta.get('public_key_spki_sha256'):raise ValueError('Verification key does not match metadata')
    with tempfile.TemporaryDirectory(prefix='sidecar-factory-') as temp:
        temp=Path(temp)
        # Snapshot inspected inputs; later writes to build files cannot change output.
        for name,data in (('boot.bin',boot),('table.bin',table),('ota.bin',ota),('app.bin',app)):(temp/name).write_bytes(data)
        (temp/'key.pem').write_bytes(key.public_bytes(serialization.Encoding.PEM,serialization.PublicFormat.SubjectPublicKeyInfo))
        subprocess.run([sys.executable,'-m','espsecure','verify-signature','--version','2','--keyfile',str(temp/'key.pem'),str(temp/'app.bin')],check=True)
        factory=temp/'firmware.factory.bin'
        subprocess.run([sys.executable,'-m','esptool','--chip','esp32s3','merge-bin','--output',str(factory),'--flash-mode','dio','--flash-freq','80m','--flash-size','keep','0x0',str(temp/'boot.bin'),'0x8000',str(temp/'table.bin'),'0x16000',str(temp/'ota.bin'),'0x20000',str(temp/'app.bin')],check=True)
        merged=factory.read_bytes()
        if merged[0x9000:0x16000]!=b'\xff'*0xd000 or merged[0x16000:0x18000]!=ota or merged[0x20000:]!=app:raise ValueError('Merged image preservation check failed')
        output.mkdir() # Never replace an existing bundle.
        (output/'firmware.factory.bin').write_bytes(merged)
        (output/'guition-480.signed.bin').write_bytes(app)
        (output/'guition-480.signed.bin.json').write_text(json.dumps(meta,indent=2)+'\n')
        (output/'verification-public.pem').write_bytes((temp/'key.pem').read_bytes())
        (output/'BUILD.json').write_text(json.dumps({'schema':1,'kind':'signed-first-install-only','board':'guition-esp32-s3-4848s040','factory_sha256':hashlib.sha256(merged).hexdigest(),'application_sha256':meta['sha256'],'public_key_spki_sha256':fingerprint,'bootloader_source_sha256':hashlib.sha256(boot).hexdigest(),'merged_bootloader_sha256':hashlib.sha256(merged[:len(boot)]).hexdigest(),'partition_sha256':hashlib.sha256(table).hexdigest(),'requires_full_erase':True,'hardware_flash_verified':False},indent=2)+'\n')
    return output


if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    for name in ('build','signed','public-key','output'):p.add_argument('--'+name,type=Path,required=True)
    a=p.parse_args()
    try:print('Staged only:',stage(a.build,a.signed,a.public_key,a.output))
    except (ValueError,OSError,subprocess.CalledProcessError) as e:raise SystemExit(str(e))
