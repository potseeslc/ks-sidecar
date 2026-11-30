#!/usr/bin/env python3
"""Test the real dispatcher against host stubs using the build's pinned cJSON."""
import json
import sys
from pathlib import Path
import subprocess
import tempfile
root = Path(__file__).resolve().parents[1]
commands = json.loads((root / 'firmware/.esphome/build/espcontrol-4848s040/build/compile_commands.json').read_text())
source = next(Path(entry['file']) for entry in commands if entry['file'].endswith('/cJSON/cJSON.c'))
with tempfile.TemporaryDirectory(prefix='sidecar-runtime-test-') as directory:
    target = Path(directory)
    subprocess.run(['cc', '-c', str(source), '-o', str(target / 'cjson.o')], check=True)
    subprocess.run(['c++', '-std=c++17', '-Wall', '-Wextra', '-Werror',
                    '-I' + str(root), '-I' + str(root / 'tests/firmware/stubs'), '-I' + str(source.parent),
                    str(root / 'tests/firmware/runtime_test.cpp'),
                    str(root / 'firmware/components/sidecar_runtime/sidecar_runtime.cpp'),
                    str(target / 'cjson.o'), *([] if sys.platform == 'darwin' else ['-lcrypto']), '-o', str(target / 'runtime-test')], check=True)
    subprocess.run([str(target / 'runtime-test')], check=True)
print('Runtime parsing and dispatch tests passed')
