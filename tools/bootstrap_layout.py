#!/usr/bin/env python3
"""Validate a private ROM system backup and prepare ONE inactive OTA selection sector.

Never connects to hardware. Does not copy NVS into its output or flash anything.
Requires the exact supported layout and two unambiguous VALID selection records.
"""
import argparse
import hashlib
import json
from pathlib import Path
import struct
import zlib

EXPECTED = [
    ('nvs',1,2,0x9000,0xd000), ('otadata',1,0,0x16000,0x2000),
    ('app0',0,0x10,0x20000,0x6f0000), ('app1',0,0x11,0x710000,0x6f0000),
    ('card_images',1,0x40,0xe00000,0x200000),
]

def prepare(data):
    if len(data)!=0x18000:raise ValueError('Expected complete 0x18000-byte system backup')
    entries=[]
    cursor=0x8000
    while cursor<0x9000:
        raw=data[cursor:cursor+32]
        magic,typ,sub,offset,size,label,flags=struct.unpack('<HBBII16sI',raw)
        if magic!=0x50aa:break
        if flags:raise ValueError('Unexpected partition flags')
        entries.append((label.rstrip(b'\0').decode('ascii'),typ,sub,offset,size));cursor+=32
    if entries!=EXPECTED:raise ValueError('Unsupported partition layout')
    if data[cursor:cursor+16]!=b'\xeb\xeb'+b'\xff'*14 or data[cursor+16:cursor+32]!=hashlib.md5(data[0x8000:cursor]).digest():
        raise ValueError('Partition table MD5 mismatch')
    records=[]
    for i in range(2):
        offset=0x16000+i*4096
        seq=struct.unpack_from('<I',data,offset)[0]
        state,crc=struct.unpack_from('<II',data,offset+24)
        if not 0<seq<0xfffffffe or state!=2 or crc!=zlib.crc32(data[offset:offset+4],0xffffffff):
            raise ValueError('Both OTA records must be intact and VALID; inspect device first')
        records.append(seq)
    if records[0]==records[1] or (records[0]-records[1])%2==0:
        raise ValueError('Ambiguous application selection')
    active=max(range(2),key=lambda i:records[i]);seq=records[active]
    slot=(seq-1)%2;target=1-slot;record=1-active
    next_seq=seq+1
    sector=bytearray(b'\xff'*4096)
    struct.pack_into('<I',sector,0,next_seq)
    struct.pack_into('<II',sector,24,0,zlib.crc32(sector[:4],0xffffffff))
    plan={'schema':1,'board':'guition-esp32-s3-4848s040',
          'system_backup_sha256':hashlib.sha256(data).hexdigest(),
          'recovery_slot':slot,'recovery_app_offset':EXPECTED[2+slot][3],
          'candidate_slot':target,'candidate_app_offset':EXPECTED[2+target][3],
          'selection_sector_offset':0x16000+record*4096,'selection_sequence':next_seq,
          'selection_state':'NEW','selection_sha256':hashlib.sha256(sector).hexdigest(),
          'write_order':['candidate application, then verify','rollback bootloader, then verify','selection sector last, then verify'],
          'never_write':['partition table','NVS','active recovery application','other OTA selection sector','eFuses']}
    return plan,bytes(sector)

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--system-backup',required=True,type=Path)
    parser.add_argument('--output-directory',required=True,type=Path)
    args=parser.parse_args()
    plan,sector=prepare(args.system_backup.read_bytes())
    args.output_directory.mkdir(mode=0o700) # Refuse existing output, never clobber.
    (args.output_directory/'selection-sector.bin').write_bytes(sector)
    (args.output_directory/'plan.json').write_text(json.dumps(plan,indent=2)+'\n')
    print(json.dumps(plan,indent=2))
if __name__=='__main__':main()
