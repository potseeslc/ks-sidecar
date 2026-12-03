"""First-install packaging must reject device state and incompatible builds."""
import hashlib
import json
from pathlib import Path
import struct
import tempfile
import unittest
from bootstrap_layout import EXPECTED
from build_signed_factory import validate_layout,validate_build


def table():
    raw=b''.join(struct.pack('<HBBII16sI',0x50aa,t,s,o,n,label.encode(),0) for label,t,s,o,n in EXPECTED)
    raw+=b'\xeb\xeb'+b'\xff'*14+hashlib.md5(raw).digest()
    return raw+b'\xff'*(3072-len(raw))


class FactoryTest(unittest.TestCase):
    def test_layout(self):
        data=table();validate_layout(data);validate_layout(data+b'\xff'*1024)
        for invalid in (data[:-1],data[:-1]+b'\x00',b'\x00'+data[1:],data[:192]+b'\x00'+data[193:]):
            with self.assertRaises(ValueError):validate_layout(invalid)
        # Correct table digest is insufficient when a partition differs.
        changed=bytearray(data);struct.pack_into('<I',changed,8,0xc000)
        changed[208:224]=hashlib.md5(changed[:192]).digest()
        with self.assertRaises(ValueError):validate_layout(bytes(changed))

    def test_refuses_saved_ota_and_unsafe_builds(self):
        with tempfile.TemporaryDirectory() as temp:
            root=Path(temp);build=root/'build';build.mkdir();(root/'src').mkdir()
            (build/'project_description.json').write_text(json.dumps({'target':'esp32s3','project_name':'espcontrol-4848s040'}))
            (root/'src/main.cpp').write_text('sidecar_runtime::SidecarRuntime sidecar_server::SidecarServer sidecar_update::NativeUpdate')
            config=root/'sdkconfig.espcontrol-4848s040'
            valid='\n'.join(('CONFIG_BOOTLOADER_APP_ROLLBACK_ENABLE=y','CONFIG_SECURE_SIGNED_APPS_NO_SECURE_BOOT=y','CONFIG_SECURE_SIGNED_APPS_RSA_SCHEME=y'))
            config.write_text(valid)
            (build/'partition_table').mkdir();(build/'partition_table/partition-table.bin').write_bytes(table())
            ota=build/'ota_data_initial.bin';ota.write_bytes(b'\xff'*8192)
            (build/'bootloader').mkdir();boot=bytearray(8192);boot[0]=0xe9;boot[12]=9
            (build/'bootloader/bootloader.bin').write_bytes(boot)
            validate_build(build)
            ota.write_bytes(b'\x01'+b'\xff'*8191)
            with self.assertRaisesRegex(ValueError,'not a device backup'):validate_build(build)
            ota.write_bytes(b'\xff'*8192)
            for unsafe in (valid.replace('CONFIG_BOOTLOADER_APP_ROLLBACK_ENABLE=y',''),valid+'\nCONFIG_SECURE_BOOT=y',valid+'\nCONFIG_SECURE_FLASH_ENC_ENABLED=y'):
                config.write_text(unsafe)
                with self.assertRaises(ValueError):validate_build(build)
            config.write_text(valid);(root/'src/main.cpp').write_text('legacy')
            with self.assertRaises(ValueError):validate_build(build)

if __name__=='__main__':unittest.main()
