#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "$0")" && pwd)
out=$root/out/lib/arm64-v8a
mkdir -p "$out" "$root/out/assets"
work=$1
mkdir "$work"
cd "$work"

fetch() {
    mkdir "$3"
    curl -fsSL --retry 3 "https://codeload.github.com/$1/tar.gz/$2" | tar xz --strip-components=1 -C "$3"
}
fetch qemu/qemu 88504569ca0b866453260fbc01f7990bbbf40b47 src
fetch Vibecoded-Emulators/Zune-HD 9829514157a8163a5aae4a9b8a655809d0703ab3 hd
fetch Vibecoded-Emulators/Zune-30 51fe4a91063975b84c77a8e71c334dabdba81547 classic
fetch exfatprogs/exfatprogs e5f9b14500298b02b9d9daba0267a5ea48cac85a exfatprogs
for n in keycodemapdb berkeley-softfloat-3 berkeley-testfloat-3; do
    fetch "qemu/$n" "$(awk '/revision/{print $3}' src/subprojects/$n.wrap)" "src/subprojects/$n"
    if [[ -d src/subprojects/packagefiles/$n ]]; then
        cp -r src/subprojects/packagefiles/$n/. src/subprojects/$n/
    fi
done
cat hd/qemu/patches/*.patch | git -C src apply --whitespace=nowarn
for f in classic/qemu/patches/000{2,5}*; do git -C src apply --whitespace=nowarn < "$f"; done
python3 "$root/host.py"
mkdir -p lists/partial arm
echo 'deb [arch=arm64] https://ports.ubuntu.com/ubuntu-ports noble main universe' > repo.list
aptargs=(-o APT::Architecture=arm64 -o Dir::Etc::sourcelist="$PWD/repo.list" -o Dir::Etc::sourceparts=- -o Dir::State::lists="$PWD/lists")
apt-get "${aptargs[@]}" update
apt-get "${aptargs[@]}" download libglib2.0-dev libpcre2-dev zlib1g-dev libpixman-1-dev libmount-dev libblkid-dev libselinux1-dev libffi-dev libfdt-dev libmspack-dev
for f in *.deb; do dpkg-deb -x "$f" arm; done
(cd exfatprogs && gcc -Iinclude -I/usr/include/blkid -DPACKAGE_VERSION='"local"' lib/*.c mkfs/*.c -o ../mkex -lblkid)
python3 "$root/templates.py" "$PWD/hd" "$PWD/classic" "$PWD/mkex" "$root/out/assets"
aarch64-linux-gnu-gcc -O2 -static-pie -s -I arm/usr/include "$root/import.c" arm/usr/lib/aarch64-linux-gnu/libmspack.a -o "$out/libimport.so"

ln -s /usr/bin/pkg-config aarch64-linux-gnu-pkg-config
export PATH=$PWD:$PATH PKG_CONFIG=/usr/bin/pkg-config
export PKG_CONFIG_SYSROOT_DIR=$PWD/arm
export PKG_CONFIG_LIBDIR=$PWD/arm/usr/lib/aarch64-linux-gnu/pkgconfig:$PWD/arm/usr/share/pkgconfig
mkdir build
cd build
../src/configure --target-list=arm-softmmu --cross-prefix=aarch64-linux-gnu- \
    --static --disable-werror --disable-docs --without-default-features \
    --enable-tcg --enable-vnc --enable-pixman --enable-fdt=system --disable-rust \
    --extra-cflags="-I$PKG_CONFIG_SYSROOT_DIR/usr/include -I$PKG_CONFIG_SYSROOT_DIR/usr/include/aarch64-linux-gnu -fPIE" \
    --extra-ldflags="-L$PKG_CONFIG_SYSROOT_DIR/usr/lib/aarch64-linux-gnu -static-pie" --without-default-devices
ninja -j"${JOBS:-8}" qemu-system-arm
aarch64-linux-gnu-strip -o "$out/libplayer.so" qemu-system-arm
