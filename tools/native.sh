#!/usr/bin/env bash
# Linux x86_64, Android NDK r27d+. Keep third-party build products outside the source tree.
set -euo pipefail
cd "$(dirname "$0")/.."
top=$PWD
work=$PWD/app/build/develop
mkdir -p "$work"
ndk=${ANDROID_NDK_HOME:-${ANDROID_HOME:?}/ndk/27.3.13750724}
bin=$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin
test -x "$bin/clang++" || { echo "Set ANDROID_NDK_HOME to your Linux NDK directory"; exit 1; }
cd "$work"
if [[ ! -f libraw.tgz ]]; then
    curl -fsSL --retry 3 https://www.libraw.org/data/LibRaw-0.22.3.tar.gz -o raw.tmp
    mv raw.tmp libraw.tgz
fi
echo '789f3c33466210a1a0907f747a97c715d21bbf4af712f257fcbbd90111b227e4  libraw.tgz' | sha256sum -c -
if [[ ! -f LibRaw-0.22.3/Makefile.am ]]; then tar xzf libraw.tgz; fi
cd LibRaw-0.22.3
for arch in ${ABIS:-arm64-v8a x86_64 armeabi-v7a}; do
  case "$arch" in
    arm64-v8a) target=aarch64-linux-android26;;
    armeabi-v7a) target=armv7a-linux-androideabi26;;
    x86_64) target=x86_64-linux-android26;;
    *) exit 1;;
  esac
  export compiler="$bin/$target-clang++" objects="$work/obj/$arch"
  out="$top/app/build/native/$arch"
  mkdir -p "$objects" "$out"
  if [[ ! -e "$objects/libraw.a" ]]; then
    sed -n '/^lib_libraw_a_SOURCES =/,/^$/p' Makefile.am | grep -Eo 'src/[A-Za-z0-9_./-]+\.cpp' |
      xargs -n 1 -P "${JOBS:-4}" bash -c '
        "$compiler" -std=c++17 -fPIC -O2 -DNDEBUG -DUSE_ZLIB -I. -w -c "$1" -o "$objects/${1//\//_}.o"
      ' _
    "$bin/llvm-ar" rcs "$objects/libraw.a" "$objects"/*.o
  fi
  "$compiler" -shared -O3 -std=c++17 -I. -DUSE_ZLIB -fPIC -Wl,-z,max-page-size=16384 -Wl,--no-undefined \
    "$top/app/src/main/cpp/"*.cpp "$objects/libraw.a" -static-libstdc++ -lz -ljnigraphics -llog -o "$out/libyohaku.so"
  "$bin/llvm-strip" --strip-unneeded "$out/libyohaku.so"
done
