import unittest
from firmware_inventory import referenced_archives


class FirmwareInventoryTest(unittest.TestCase):
    def test_only_memory_map_object_references(self):
        text = '''Archive member included to satisfy reference
old.a(discarded.o)
Discarded input sections
old.a(also_discarded.o)
Linker script and memory map
LOAD merely_loaded.a
 .text 0x42000000 0x40 esp-idf/component/libcomponent.a(used.o)
 .rodata 0x3c000000 0x20 esp-idf/component/libcomponent.a(used.o)
 .text 0x42000040 0x20 /compiler/lib/libgcc.a(div.o)
'''
        self.assertEqual(referenced_archives(text), ['/compiler/lib/libgcc.a', 'esp-idf/component/libcomponent.a'])

    def test_rejects_missing_or_ambiguous_map(self):
        for text in ('', 'Linker script and memory map\nLOAD unused.a',
                     'Linker script and memory map\nLinker script and memory map'):
            with self.assertRaises(ValueError):
                referenced_archives(text)


if __name__ == '__main__':
    unittest.main()
