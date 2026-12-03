#!/usr/bin/env python3
"""Exercise signing with a real compiled app and ephemeral keys; never flash."""
import argparse
import subprocess
import sys
import tempfile
from pathlib import Path
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from sign_firmware import sign_image


def run(source):
    with tempfile.TemporaryDirectory(prefix='sidecar-sign-test-') as root:
        root = Path(root)
        key = root/'test-key.pem'
        private = rsa.generate_private_key(public_exponent=65537, key_size=3072)
        key.write_bytes(private.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption()))
        key.chmod(0o600)
        output = root/'signed.bin'
        metadata = sign_image(source, key, output)
        assert metadata['size'] == output.stat().st_size
        wrong_key = rsa.generate_private_key(public_exponent=65537, key_size=3072)
        public = root/'wrong-public.pem'
        public.write_bytes(wrong_key.public_key().public_bytes(serialization.Encoding.PEM, serialization.PublicFormat.SubjectPublicKeyInfo))
        verify = [sys.executable, '-m', 'espsecure', 'verify-signature', '--version', '2', '--keyfile', str(public)]
        assert subprocess.run(verify + [str(output)], capture_output=True).returncode != 0
        public.write_bytes(private.public_key().public_bytes(serialization.Encoding.PEM, serialization.PublicFormat.SubjectPublicKeyInfo))
        tampered = bytearray(output.read_bytes())
        tampered[1000] ^= 1
        tampered_path = root/'tampered.bin'
        tampered_path.write_bytes(tampered)
        assert subprocess.run(verify + [str(tampered_path)], capture_output=True).returncode != 0
        rejected = 0

        def reject(image, destination=output):
            nonlocal rejected
            try:
                sign_image(image, key, destination)
            except ValueError:
                rejected += 1
                return
            raise AssertionError('Unsafe input was accepted')

        reject(source)  # Never overwrite an existing signed artifact.
        original = Path(source).read_bytes()
        for name, data in [('corrupt', original[:1000] + bytes([original[1000] ^ 1]) + original[1001:]),
                           ('truncated', original[:-32]),
                           ('bundle', original + b'extra'),
                           ('descriptor', original[:32] + b'xxxx' + original[36:]),
                           ('chip', original[:12] + b'\0\0' + original[14:])]:
            candidate = root/(name+'.bin')
            candidate.write_bytes(data)
            reject(candidate, root/(name+'-signed.bin'))
        key.chmod(0o644)
        reject(source, root/'unsafe-key.bin')
        assert rejected == 7
        print('Signing verified; seven invalid input/publication cases rejected. No device changes.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('application', type=Path)
    run(parser.parse_args().application)
