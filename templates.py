import os, struct, subprocess, sys
from pathlib import Path

hd, classic, mkfs, target = map(Path, sys.argv[1:])
target.mkdir(exist_ok=True, parents=True)
run = subprocess.check_call

def pack(name, disk):
    with open(disk, 'rb') as f, open(target / name, 'wb') as out:
        out.write(struct.pack('<Q', os.fstat(f.fileno()).st_size))
        pos = 0
        while pos < os.fstat(f.fileno()).st_size:
            try:
                pos = os.lseek(f.fileno(), pos, os.SEEK_DATA)
            except OSError as e:
                if e.errno == 6:
                    break
                raise
            end = os.lseek(f.fileno(), pos, os.SEEK_HOLE)
            while pos < end:
                f.seek(pos)
                block = f.read(min(65536, end - pos))
                if block.strip(bytes(1)):
                    out.write(struct.pack('<QI', pos, len(block)))
                    out.write(block)
                pos += len(block)

run(['python3', classic / 'tools/mkdisk.py', 'classic.img', '30'])
pack('classic', 'classic.img')
sector = 2048
mbr = bytearray(512)
struct.pack_into('<I', mbr, 440, 0x5A554E45)
mbr[510:] = bytes([85, 170])
start = 2048
with open('hd.img', 'wb') as disk:
    disk.truncate(16 << 30)
    for i, (label, size) in enumerate([('', 52 << 20), ('ZUNEOS', 512 << 20), ('ZUNEDATA', (16 << 30) - (568 << 20))]):
        n = size // sector
        struct.pack_into('<BBBBBBBBII', mbr, 446 + i*16, 0,254,255,255,7 if i else 33,254,255,255,start,n)
        if label:
            with open(label,'w+b') as part:
                part.truncate(size)
                run([mkfs, '-P', 'none', '-s', '2048', '-L', label, label])
                disk.seek(start*sector)
                disk.write(part.read(8 << 20))
                assert os.lseek(part.fileno(), 8 << 20, os.SEEK_HOLE) == 8 << 20
        start += n
    disk.seek(0)
    disk.write(mbr)
sys.path.insert(0, str(hd / 'tools/media'))
import zconfig
settings = zconfig.empty()
zconfig.put(settings, zconfig.NOT_SET_UP, bytes(4))
zconfig.put(settings, zconfig.HOME_PAGE, struct.pack('<I', 2))
zconfig.check(settings)

def checksum(data):
    value = 0
    for b in data:
        value = (((value & 1) << 15) + (value >> 1) + b) & 65535
    return value

# exFAT contiguous stream in clusters 5 through 12 following bitmap, upcase and root.
with open('hd.img','r+b') as disk:
    heap = (56 + 2) << 20
    disk.seek(heap)
    assert disk.read(2) == bytes([7,0]) and len(settings) == 8*32768
    disk.seek(heap)
    disk.write(bytes([255,7]))
    entry = bytearray(96)
    name = 'zconfig.dat'
    struct.pack_into('<BBHH',entry,0,0x85,2,0,32)
    struct.pack_into('<BBBBH',entry,32,0xc0,3,0,len(name),checksum(name.upper().encode('utf-16le')))
    struct.pack_into('<Q4xIQ',entry,40,len(settings),5,len(settings))
    entry[64] = 0xc1
    entry[66:66+2*len(name)] = name.encode('utf-16le')
    struct.pack_into('<H',entry,2,checksum(entry[:2]+entry[4:]))
    root = heap + 65536 + 128
    disk.seek(root)
    assert not any(disk.read(96))
    disk.seek(root)
    disk.write(entry)
    disk.seek(heap+3*32768)
    disk.write(settings)
pack('hd', 'hd.img')
