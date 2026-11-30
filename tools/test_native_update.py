#!/usr/bin/env python3
"""Test the real adapter's ordering against a fake flash backend, never a device."""
from pathlib import Path
import subprocess
import sys
import tempfile
root=Path(__file__).resolve().parents[1]
with tempfile.TemporaryDirectory(prefix='sidecar-native-update-') as temp:
    output=Path(temp)/'test'
    args=['c++','-std=c++20','-Wall','-Wextra','-Werror',
          '-DCONFIG_SECURE_SIGNED_APPS_NO_SECURE_BOOT=1',
          '-DCONFIG_SECURE_SIGNED_ON_UPDATE_NO_SECURE_BOOT=1',
          '-DCONFIG_BOOTLOADER_APP_ROLLBACK_ENABLE=1','-DUSE_OTA_ROLLBACK',
          '-I'+str(root),'-I'+str(root/'tests/firmware/update_stubs'),'-I'+str(root/'tests/firmware/stubs'),
          str(root/'tests/firmware/native_update_test.cpp'),
          str(root/'firmware/components/sidecar_update/ota/native_update.cpp'),
          *([] if sys.platform=='darwin' else ['-lcrypto']),'-o',str(output)]
    subprocess.run(args,check=True)
    subprocess.run([str(output)],check=True)
    unsigned=[arg for arg in args if not arg.startswith('-DCONFIG_SECURE_SIGNED')]
    result=subprocess.run(unsigned,capture_output=True,text=True)
    assert result.returncode!=0 and 'require native signed application verification' in result.stderr
print('Native adapter digest/signature ordering and unsigned-build guard passed')
