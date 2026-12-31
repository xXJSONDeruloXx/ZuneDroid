from pathlib import Path
import sys

root = Path('src')
def change(name, old, new):
    path = root / name
    text = path.read_text()
    assert text.count(old) == 1, name
    path.write_text(text.replace(old, new))

change('system/main.c', 'int main(int argc, char **argv)', '''#include <sys/prctl.h>
int main(int argc, char **argv)''')
change('system/main.c', '    qemu_init(argc, argv);', '''    prctl(PR_SET_PDEATHSIG, SIGTERM);
    if (getppid() == 1) return 1;
    qemu_init(argc, argv);''')
change('audio/wavaudio.c', 'wav->f = fopen(wav_path, "wb");',
       'wav->f = !strcmp(wav_path, "-") ? stdout : fopen(wav_path, "wb");')
if len(sys.argv) == 1:
    change('meson.build', "find_library('fdt',", f"find_library('fdt', dirs: '{Path.cwd()}/arm/usr/lib/aarch64-linux-gnu',")
    (root / 'configs/devices/arm-softmmu/default.mak').write_text("""CONFIG_FSL_IMX31=y
CONFIG_ZUNEHD=y
CONFIG_ARM_GICV5=y
CONFIG_PFLASH_CFI01=y
""")
