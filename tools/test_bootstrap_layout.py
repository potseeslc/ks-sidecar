import hashlib
import struct
import unittest
import zlib
from bootstrap_layout import EXPECTED,prepare

def fixture():
    data=bytearray(b'\xff'*0x18000)
    cursor=0x8000
    for name,typ,sub,offset,size in EXPECTED:
        struct.pack_into('<HBBII16sI',data,cursor,0x50aa,typ,sub,offset,size,name.encode(),0);cursor+=32
    data[cursor:cursor+16]=b'\xeb\xeb'+b'\xff'*14
    data[cursor+16:cursor+32]=hashlib.md5(data[0x8000:cursor]).digest()
    for offset,seq in ((0x16000,3),(0x17000,2)):
        struct.pack_into('<I',data,offset,seq)
        struct.pack_into('<II',data,offset+24,2,zlib.crc32(data[offset:offset+4],0xffffffff))
    return data
class BootstrapTest(unittest.TestCase):
    def test_inactive_only(self):
        original=fixture();before=bytes(original);plan,sector=prepare(original)
        self.assertEqual(before,original)
        self.assertEqual(plan['candidate_app_offset'],0x710000)
        self.assertEqual(plan['recovery_app_offset'],0x20000)
        self.assertEqual(plan['selection_sector_offset'],0x17000)
        self.assertEqual(len(sector),4096)
        self.assertEqual(struct.unpack_from('<I',sector,24)[0],0)
        self.assertEqual(struct.unpack_from('<I',sector,28)[0],zlib.crc32(sector[:4],0xffffffff))
    def test_opposite_slot(self):
        data=fixture();struct.pack_into('<I',data,0x17000,4)
        struct.pack_into('<I',data,0x17000+28,zlib.crc32(data[0x17000:0x17004],0xffffffff))
        plan,_=prepare(data);self.assertEqual(plan['candidate_app_offset'],0x20000);self.assertEqual(plan['selection_sector_offset'],0x16000)
    def test_corruption_or_pending_rejected(self):
        for offset in (0x8000,0x8008,0x80a0+16,0x16000,0x16000+24,0x17000+28):
            data=fixture();data[offset]^=1
            with self.assertRaises(ValueError):prepare(data)
        with self.assertRaises(ValueError):prepare(fixture()[:-1])
if __name__=='__main__':unittest.main()
