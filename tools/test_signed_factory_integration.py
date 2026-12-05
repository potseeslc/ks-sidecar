#!/usr/bin/env python3
"""Exercise factory staging with a compiled signed-profile app and disposable keys."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import tempfile
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from sign_firmware import sign_image
from build_signed_factory import stage


def run(build):
    build=Path(build).resolve()
    with tempfile.TemporaryDirectory(prefix='sidecar-factory-test-') as directory:
        root=Path(directory);fixture=root/'project';copy=fixture/'build';copy.mkdir(parents=True)
        for name in ('project_description.json','espcontrol-4848s040.bin','ota_data_initial.bin','partition_table/partition-table.bin','bootloader/bootloader.bin'):
            destination=copy/name;destination.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(build/name,destination)
        (fixture/'src').mkdir()
        shutil.copyfile(build.parent/'src/main.cpp',fixture/'src/main.cpp')
        shutil.copyfile(build.parent/'sdkconfig.espcontrol-4848s040',fixture/'sdkconfig.espcontrol-4848s040')
        private=rsa.generate_private_key(public_exponent=65537,key_size=3072)
        key=root/'test-private.pem';key.write_bytes(private.private_bytes(serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.NoEncryption()));key.chmod(0o600)
        public=root/'public.pem';public.write_bytes(private.public_key().public_bytes(serialization.Encoding.PEM,serialization.PublicFormat.SubjectPublicKeyInfo))
        app=root/'signed.bin';metadata=sign_image(copy/'espcontrol-4848s040.bin',key,app)
        out=root/'accepted';stage(copy,app,public,out)
        factory=(out/'firmware.factory.bin').read_bytes();signed=app.read_bytes()
        assert factory[0x20000:]==signed
        assert factory[0x9000:0x18000]==b'\xff'*0xf000
        assert (out/'guition-480.signed.bin').read_bytes()==signed
        assert set(p.name for p in out.iterdir())=={'firmware.factory.bin','guition-480.signed.bin','guition-480.signed.bin.json','verification-public.pem','BUILD.json'}
        records=json.loads((out/'BUILD.json').read_text())
        assert records['factory_sha256']==hashlib.sha256(factory).hexdigest()
        assert records['hardware_flash_verified'] is False
        rejected=0
        def reject(destination,verification=public):
            nonlocal rejected
            existed=destination.exists()
            try:stage(copy,app,verification,destination)
            except (ValueError,subprocess.CalledProcessError):
                rejected+=1
                if not existed:assert not destination.exists(), 'Rejected bundle must not be published'
                return
            raise AssertionError('Invalid bundle accepted')
        reject(out) # Existing bundle is immutable.
        wrong=rsa.generate_private_key(public_exponent=65537,key_size=3072)
        wrong_public=root/'wrong-public.pem';wrong_public.write_bytes(wrong.public_key().public_bytes(serialization.Encoding.PEM,serialization.PublicFormat.SubjectPublicKeyInfo))
        reject(root/'wrong-key',wrong_public)
        meta_path=Path(str(app)+'.json')
        # Forging metadata to match a wrong key must still fail cryptographic verification.
        forged=dict(metadata);forged['public_key_spki_sha256']=hashlib.sha256(wrong.public_key().public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)).hexdigest()
        meta_path.write_text(json.dumps(forged));reject(root/'forged-key',wrong_public)
        meta_path.write_text(json.dumps(metadata))
        raw_path=copy/'espcontrol-4848s040.bin';raw=raw_path.read_bytes()
        raw_path.write_bytes(raw[:1000]+bytes([raw[1000]^1])+raw[1001:]);reject(root/'different-build')
        # Consistent hashes and matching source prefixes must not replace signature checking.
        changed=bytearray(signed);changed[1000]^=1;app.write_bytes(changed)
        forged=dict(metadata);forged['sha256']=hashlib.sha256(changed).hexdigest();forged['source_sha256']=hashlib.sha256(raw_path.read_bytes()).hexdigest()
        meta_path.write_text(json.dumps(forged));reject(root/'tampered-signature')
        raw_path.write_bytes(raw);app.write_bytes(signed);meta_path.write_text(json.dumps(metadata))
        ota=copy/'ota_data_initial.bin';ota.write_bytes(b'\x01'+b'\xff'*8191);reject(root/'saved-device-state')
        assert rejected==6
        print('Real signed factory staging passed; six invalid bundles rejected. No hardware changes.')

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('build',type=Path);run(p.parse_args().build)
