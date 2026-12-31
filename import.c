// SPDX-License-Identifier: GPL-2.0-only
#include <mspack.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define require(x) do { if (!(x)) { fprintf(stderr, "Import failed at %d", __LINE__); exit(1); } } while (0)
static uint32_t read32(FILE *f) {
    uint32_t n;
    require(fread(&n,4,1,f)==1);
    return n;
}

static void region(FILE *disk, const char *path, uint32_t offset, uint32_t max,
                   uint16_t order, uint8_t *entry) {
    FILE *f = fopen(path,"rb");
    require(f && !fseek(f,7,SEEK_SET));
    uint32_t start = read32(f), len = read32(f);
    require(len <= max && len >= 80);
    uint8_t *data = calloc(len,1);
    require(data);
    for (;;) {
        uint32_t addr = read32(f), size = read32(f), sum = read32(f);
        if (!addr && !sum) break;
        require(addr >= start && size <= len && addr-start <= len-size);
        require(fread(data+(addr-start),1,size,f)==size);
    }
    fclose(f);
    uint32_t *hdr = (uint32_t *)(data+0x44);
    require(hdr[1] <= len-16);
    uint32_t *toc = (uint32_t *)(data+hdr[1]);
    uint32_t fields[] = {hdr[0]-hdr[1],toc[3]-toc[2],max,order | 65536};
    memcpy(entry, fields, sizeof fields);
    strcpy((char *)entry+20,path);
    require(!fseek(disk,offset,SEEK_SET) && fwrite(data,1,len,disk)==len);
    if (!order) {
        FILE *rom = fopen("irom","wb");
        uint32_t table = 0xffff1000;
        require(rom && len >= 0x974460+1904);
        require(!fseek(rom,0xf0040,SEEK_SET) && fwrite(&table,4,1,rom)==1);
        require(!fseek(rom,0xf1000,SEEK_SET) && fwrite(data+0x974460,1,1904,rom)==1904);
        require(!fseek(rom,0xfffff,SEEK_SET) && fputc(0,rom)==0 && !fclose(rom));
    }
    free(data);
}

// The caller accepts only the exact reference CAB hashes.
int main(int argc, char **argv) {
    require(argc==2);
    int hd = !strcmp(argv[1],"hd");
    struct mscab_decompressor *d = mspack_create_cab_decompressor(NULL);
    require(d);
    struct mscabd_cabinet *cab = d->open(d,"update.cab");
    require(cab);
    int found = 0;
    for (struct mscabd_file *f = cab->files; f; f=f->next) {
        if (!strcasecmp(f->filename,"nk.bin")) {
            require(!d->extract(d,f,"nk.bin"));
            found |= 1;
        } else if (hd && !strcasecmp(f->filename,"ext.bin")) {
            require(!d->extract(d,f,"ext.bin"));
            found |= 2;
        }
    }
    d->close(d,cab);
    mspack_destroy_cab_decompressor(d);
    require(found==(hd?3:1));
    if (hd) {
        FILE *disk = fopen("disk","r+b");
        require(disk);
        uint8_t chain[1324] = {2};
        uint32_t base = 4194304;
        region(disk,"nk.bin",base+4096,12320768,0,chain+4);
        region(disk,"ext.bin",base+4096+12320768,39649280,1,chain+664);
        require(!fseek(disk,base,SEEK_SET) && fwrite(chain,1,sizeof chain,disk)==sizeof chain);
        require(!fclose(disk));
    }
    return 0;
}
