"""Prevent a legacy/wrong-board build from being labeled as standalone Sidecar."""
import json
from pathlib import Path
import tempfile
import unittest
from build_site import standalone_build

class StandaloneBuildTest(unittest.TestCase):
    def test_rejects_legacy_same_project_name(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp);build=root/'build';build.mkdir();(root/'src').mkdir()
            (build/'project_description.json').write_text(json.dumps({'target':'esp32s3','project_name':'espcontrol-4848s040'}))
            (root/'sdkconfig.espcontrol-4848s040').write_text('# CONFIG_SECURE_SIGNED_APPS_NO_SECURE_BOOT is not set\n')
            generated=root/'src/main.cpp';generated.write_text('legacy espcontrol')
            with self.assertRaises(ValueError):standalone_build(build)
            generated.write_text('sidecar_runtime::SidecarRuntime sidecar_server::SidecarServer')
            self.assertEqual(standalone_build(build)['target'],'esp32s3')
            (root/'sdkconfig.espcontrol-4848s040').write_text('CONFIG_SECURE_SIGNED_APPS_NO_SECURE_BOOT=y\n')
            with self.assertRaises(ValueError):standalone_build(build)
            (build/'project_description.json').write_text(json.dumps({'target':'esp32','project_name':'espcontrol-4848s040'}))
            with self.assertRaises(ValueError):standalone_build(build)

if __name__=='__main__':unittest.main()
