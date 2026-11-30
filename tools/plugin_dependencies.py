"""Fetch hash-pinned runtime dependencies; package only classes and required SPI."""
import hashlib
from pathlib import Path
import urllib.request
import urllib.error
import time
import zipfile

DEPENDENCIES = (
    ('com/google/code/gson/gson/2.11.0/gson-2.11.0.jar', '57928d6e5a6edeb2abd3770a8f95ba44dce45f3b23b7a9dc2b309c581552a78b'),
    ('org/java-websocket/Java-WebSocket/1.6.0/Java-WebSocket-1.6.0.jar', 'eae29213e4f16515639c28957200f011b3967fffcada1962cf0255d24919c22f'),
    ('org/slf4j/slf4j-api/2.0.13/slf4j-api-2.0.13.jar', 'e7c2a48e8515ba1f49fa637d57b4e2f590b3f5bd97407ac699c3aa5efb1204a9'),
    ('org/slf4j/slf4j-nop/2.0.13/slf4j-nop-2.0.13.jar', '8962a107b4a8bdf80b6c17e470cd3614ad3329643833ff5cf0c60c7dce9deaac'),
)
SPI = 'META-INF/services/org.slf4j.spi.SLF4JServiceProvider'

def download(path):
    """Retry transient repository failures only; checksum validation stays mandatory."""
    for attempt in range(3):
        try:
            with urllib.request.urlopen('https://repo.maven.apache.org/maven2/' + path, timeout=30) as response:
                return response.read(2 * 1024 * 1024 + 1)
        except urllib.error.HTTPError as error:
            if error.code not in (429, 500, 502, 503, 504) or attempt == 2:
                raise
            hint = error.headers.get('Retry-After', '') if error.headers else ''
            delay = min(30, max(2 ** (attempt + 1), int(hint))) if hint.isdigit() else 2 ** (attempt + 1)
            error.close()
            time.sleep(delay)

def dependencies(cache: Path):
    cache.mkdir(parents=True, exist_ok=True)
    result = []
    for path, expected in DEPENDENCIES:
        destination = cache / path.rsplit('/', 1)[-1]
        if destination.exists():
            data = destination.read_bytes()
        else:
            data = download(path)
        if hashlib.sha256(data).hexdigest() != expected:
            raise ValueError('Dependency checksum mismatch: ' + destination.name)
        if not destination.exists():
            destination.write_bytes(data)
        result.append(destination)
    return result

def unpack_classes(jars, folder: Path):
    """Avoid Java 9 multi-release module descriptors on Android's DEX path."""
    folder.mkdir(parents=True, exist_ok=True)
    resources = {}
    for jar in jars:
        with zipfile.ZipFile(jar) as archive:
            for name in archive.namelist():
                if name == SPI:
                    resources[name] = archive.read(name)
                if not name.endswith('.class') or name.startswith('META-INF/') or name == 'module-info.class':
                    continue
                parts = Path(name).parts
                if name.startswith('/') or '..' in parts:
                    raise ValueError('Invalid dependency entry')
                destination = folder / name
                if destination.exists():
                    raise ValueError('Duplicate dependency class: ' + name)
                destination.parent.mkdir(parents=True, exist_ok=True)
                destination.write_bytes(archive.read(name))
    return resources
