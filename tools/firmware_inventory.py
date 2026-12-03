#!/usr/bin/env python3
"""Inventory archives referenced by a compiled firmware linker map.

Evidence for a license audit, not a license determination or a complete SBOM.
LOAD-only and discarded-section entries are excluded. Debug-section references
can remain, so these are referenced archives, not a claim every object is shipped.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re


def referenced_archives(text):
    marker = 'Linker script and memory map'
    if text.count(marker) != 1:
        raise ValueError('Expected one GNU linker memory map')
    result = sorted(set(re.findall(r'([^\s()]+\.a)\([^()]+\)', text.split(marker, 1)[1])))
    if not result:
        raise ValueError('No archive object references found')
    return result


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def inventory(build):
    build = Path(build).resolve()
    project = json.loads((build / 'project_description.json').read_text())
    if project.get('target') != 'esp32s3':
        raise ValueError('Expected ESP32-S3 build')
    name = project['project_name']
    if not re.fullmatch(r'[A-Za-z0-9_-]+', name):
        raise ValueError('Invalid project name')
    linkmap = build / (name + '.map')
    roots = [('build', build), ('esp-idf', Path(project['idf_path']).resolve())]
    compiler = Path(project['c_compiler']).resolve()
    roots.append(('toolchain', compiler.parent.parent))
    archives = []
    for raw in referenced_archives(linkmap.read_text()):
        path = (build / raw).resolve()
        label = None
        for prefix, root in roots:
            try:
                label = prefix + '/' + path.relative_to(root).as_posix()
                break
            except ValueError:
                pass
        if label is None:
            raise ValueError('Archive outside recorded build/IDF/compiler roots')
        if not path.is_file():
            raise ValueError('Missing referenced archive: ' + label)
        archives.append({'archive': label, 'sha256': digest(path), 'size': path.stat().st_size})
    return {
        'schema': 1,
        'scope': 'Linker-map archive references; manual licensing review still required',
        'target': project['target'],
        'project': name,
        'artifacts': {suffix: digest(build / (name + suffix)) for suffix in ('.map', '.elf', '.bin')},
        'archives': archives,
        'limitations': [
            'Does not assign licenses or prove redistribution compliance.',
            'Debug references can include archives whose code was discarded.',
            'Generated source, fonts, ROM symbols and direct object files need separate review.',
            'Archive hashes identify build inputs, not per-object linked bytes.',
        ],
    }


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('build', type=Path)
    args = parser.parse_args()
    print(json.dumps(inventory(args.build), indent=2))
