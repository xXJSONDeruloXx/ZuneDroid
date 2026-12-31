"""Run from WSL. Optionally pass Keel and Pavo CABs for extraction checks."""
import hashlib
import struct
import sys
import tempfile
import subprocess
from pathlib import Path

base = Path(__file__).resolve().parent / 'out'
lib = base / 'lib/arm64-v8a'
machines = subprocess.check_output(['qemu-aarch64', lib/'libplayer.so', '-M', 'help'])
for name in (b'zune30 ', b'zunehd '):
    assert name in machines

for index, (model, size) in enumerate((('classic',30), ('hd',16))):
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        with (base/'assets'/model).open('rb') as src, (root/'disk').open('w+b') as dest:
            length, = struct.unpack('<Q', src.read(8))
            assert length == size << 30
            dest.truncate(length)
            while header := src.read(12):
                offset, count = struct.unpack('<QI', header)
                assert 0 < count <= 65536 and offset + count <= length
                dest.seek(offset)
                assert dest.write(src.read(count)) == count
            dest.seek(510)
            assert dest.read(2) == bytes([85,170])
            dest.seek(4<<20)
            if index:
                assert not any(dest.read(52<<20))
                dest.seek(56<<20)
                assert dest.read(11)[3:] == b'EXFAT   '
            else:
                dest.seek(446+8)
                dest.seek(struct.unpack('<I',dest.read(4))[0]*512+82)
                assert dest.read(8)==b'FAT32   '
        if len(sys.argv)==3:
            (root/'update.cab').symlink_to(Path(sys.argv[index+1]).resolve())
            subprocess.run(['qemu-aarch64',lib/'libimport.so',model],cwd=root,check=True)
            def digest(name):
                return hashlib.sha256((root/name).read_bytes()).hexdigest()
            if index:
                assert digest('nk.bin')=='43b4efcc5718e123d929873f3951e6500564c0733e422d8ec7bfad4d39dc2963'
                assert digest('ext.bin')=='c2255daab91fbf013a0dd615da6ebb52865de511910e57a1700514b123821b63'
                assert (root/'irom').stat().st_size==1048576
                with (root/'disk').open('rb') as disk:
                    disk.seek(4194304)
                    assert struct.unpack('<I',disk.read(4))==(2,)
            else:
                assert digest('nk.bin')=='81951eaf10feb868e2f2818aea64d15f0b2b6484458454c2655efd0668c13a11'
        print(model, 'OK')
