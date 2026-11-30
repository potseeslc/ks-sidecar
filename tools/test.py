#!/usr/bin/env python3
"""Compile and execute the plugin behavior tests against the packaged SDK."""
import os
from pathlib import Path
import subprocess
import tempfile
from plugin_dependencies import dependencies
from android_sdk import android_platform
ROOT = Path(__file__).resolve().parents[1]
java_home = os.environ.get('JAVA_HOME')
def java(name):
    return str(Path(java_home) / 'bin' / name) if java_home else name
sdk = ROOT / 'dist/kiosk-plugin-sdk-1.jar'
if not sdk.exists():
    raise SystemExit('Run tools/build.py first to compile the published SDK.')
dependency_jars = dependencies(ROOT / 'dist/dependencies')
platform = android_platform(Path(os.environ.get("ANDROID_HOME", os.environ.get("ANDROID_SDK_ROOT", str(Path.home()/"android-sdk")))), None)
classpath = os.pathsep.join([str(sdk), str(platform), *map(str, dependency_jars)])
with tempfile.TemporaryDirectory() as temp:
    files = list((ROOT/'src').rglob('*.java')) + list((ROOT/'tests').rglob('*.java'))
    subprocess.run([java('javac'), '--release', '8', '-cp', classpath, '-d', temp, *map(str,files)], check=True)
    certs=[]
    for i in range(2):
        cert=Path(temp)/f'panel-{i}.pem'
        subprocess.run(['openssl','req','-x509','-newkey','ec','-pkeyopt','ec_paramgen_curve:P-256',
                        '-nodes','-keyout',str(Path(temp)/f'key-{i}.pem'),'-out',str(cert),
                        '-days','1','-subj','/CN=Sidecar test'],check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        certs.append(str(cert))
    subprocess.run([java('java'), '-ea', '-cp', os.pathsep.join([temp,classpath]),
                    'us.colterw.kiosk.companion.PluginTest',*certs], check=True)
