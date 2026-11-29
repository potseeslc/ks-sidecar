#!/usr/bin/env python3
"""Fetch upstream partition layout, license and required notice; never flash a device."""
from pathlib import Path
from urllib.request import urlopen
ROOT = Path(__file__).resolve().parents[1]
BASE = 'https://raw.githubusercontent.com/jtenniswood/espcontrol/v2.16.1/'
OUT = ROOT / 'panel/upstream'
OUT.mkdir(exist_ok=True)
for source, name in [('common/device/partitions_16mb_card_images.csv', 'partitions_16mb_card_images.csv'), ('LICENSE', 'LICENSE'), ('NOTICE', 'NOTICE')]:
    with urlopen(BASE + source, timeout=30) as response:
        data = response.read()
    (OUT / name).write_bytes(data)
print('Fetched ESPControl v2.16.1 partition layout, license and required notice; no device changed.')
