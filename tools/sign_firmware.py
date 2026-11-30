#!/usr/bin/env python3
"""Sign an application with Espressif SBv2 RSA-PSS; never flash or change eFuses.

Run using the pinned ESPHome/esptool Python environment. An external RSA-3072
private key is required. This produces a signed image, not an OTA-ready release.
"""
import argparse
import hashlib
import json
import io
from pathlib import Path
import subprocess
import sys
import tempfile
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from esptool.bin_image import ESP32S3FirmwareImage


def sign_image(source, key, output):
    source, key, output = map(lambda p: Path(p).resolve(), (source, key, output))
    if output.exists() or Path(str(output)+'.json').exists():
        raise ValueError('Choose a new output path; existing artifacts are never replaced')
    if source == key or output == key:
        raise ValueError('Key and firmware paths must differ')
    if key.stat().st_mode & 0o077:
        raise ValueError('Private signing key must have owner-only permissions')
    private = serialization.load_pem_private_key(key.read_bytes(), password=None)
    if not isinstance(private, rsa.RSAPrivateKey) or private.key_size != 3072:
        raise ValueError('ESP32-S3 signing requires an RSA-3072 private key')
    data=source.read_bytes()
    # Espressif application image, never a merged factory/bootloader bundle.
    if len(data)<100_000 or len(data)>0x6f0000-4096 or data[0]!=0xe9 or int.from_bytes(data[12:14],'little')!=9:
        raise ValueError('Expected an ESP32-S3 application image fitting the Sidecar OTA slot')
    if int.from_bytes(data[32:36], 'little') != 0xabcd5432 or data[80:112].split(b'\0', 1)[0] != b'espcontrol-4848s040':
        raise ValueError('Expected the standalone Sidecar application descriptor')
    try:
        image = ESP32S3FirmwareImage(io.BytesIO(data))
    except Exception as error:
        raise ValueError('Malformed application image') from error
    if image.checksum != image.calculate_checksum() or not image.append_digest or image.stored_digest != image.calc_digest:
        raise ValueError('Application checksum or SHA-256 digest is invalid')
    if len(data) != image.data_length + 32:
        raise ValueError('Expected an unsigned application without trailing bundle data')
    output.parent.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(prefix='sidecar-sign-',dir=output.parent) as temp:
        temp=Path(temp);signed=temp/'signed.bin';public=temp/'public.pem'
        inspected = temp/'inspected.bin'
        inspected.write_bytes(data)
        public.write_bytes(private.public_key().public_bytes(serialization.Encoding.PEM,serialization.PublicFormat.SubjectPublicKeyInfo))
        # Do not implement the signature block or padding ourselves.
        subprocess.run([sys.executable,'-m','espsecure','sign-data','--version','2','--keyfile',str(key),'--output',str(signed),str(inspected)],check=True)
        subprocess.run([sys.executable,'-m','espsecure','verify-signature','--version','2','--keyfile',str(public),str(signed)],check=True)
        if signed.stat().st_size>0x6f0000:raise ValueError('Signed image exceeds the application slot')
        result=signed.read_bytes()
        # Exclusive publication avoids replacing a file created during signing.
        with output.open('xb') as f:f.write(result)
        metadata={'schema':1,'kind':'signed-application-only','board':'guition-esp32-s3-4848s040',
                  'scheme':'espressif-sbv2-rsa3072','sha256':hashlib.sha256(result).hexdigest(),
                  'size':len(result),'source_sha256':hashlib.sha256(data).hexdigest(),
                  'public_key_spki_sha256':hashlib.sha256(private.public_key().public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)).hexdigest()}
        with Path(str(output)+'.json').open('x') as f:json.dump(metadata,f,indent=2);f.write('\n')
    return metadata


def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--input',type=Path,required=True);p.add_argument('--key',type=Path,required=True);p.add_argument('--output',type=Path,required=True)
    args=p.parse_args()
    try:result=sign_image(args.input,args.key,args.output)
    except (ValueError,OSError,subprocess.CalledProcessError) as e:raise SystemExit(str(e))
    print('Signed application verified:',result['sha256'])
    print('No flashing performed. OTA/bootloader compatibility must be verified separately.')
if __name__=='__main__':main()
