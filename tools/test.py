#!/usr/bin/env python3
"""Compile and execute the plugin behavior tests against the packaged SDK."""
import os
from pathlib import Path
import subprocess
import tempfile
ROOT = Path(__file__).resolve().parents[1]
java_home = os.environ.get('JAVA_HOME')
def java(name):
    return str(Path(java_home) / 'bin' / name) if java_home else name
sdk = ROOT / 'dist/kiosk-plugin-sdk-1.jar'
if not sdk.exists():
    raise SystemExit('Run tools/build.py first to compile the published SDK.')
with tempfile.TemporaryDirectory() as temp:
    files = list((ROOT/'src').rglob('*.java')) + list((ROOT/'tests').rglob('*.java'))
    subprocess.run([java('javac'), '--release', '8', '-cp', str(sdk), '-d', temp, *map(str,files)], check=True)
    subprocess.run([java('java'), '-ea', '-cp', os.pathsep.join([temp,str(sdk)]), 'us.colterw.kiosk.companion.PluginTest'], check=True)
