#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the Android NDK r28c directory}"
toolchain="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
cache="${XRAY_CACHE:-$PWD/build/deps}"
mkdir -p "$cache"
commit=cb0b20ee851d7fd68a903756b0c6ae3cd6486349
cache=$(realpath "$cache")
for arch in arm64-v8a x86_64 armeabi-v7a x86; do
    case "$arch" in
        arm64-v8a) target=aarch64; platform=arm64-v8a ;;
        x86_64) target=x86_64; platform=amd64 ;;
        armeabi-v7a) target=armv7a; platform=arm ;;
        x86) target=i686; platform=386 ;;
    esac
    dir=build/native/lib/$arch
    mkdir -p "$dir"
    suffix=android
    if [[ "$platform" = arm || "$platform" = 386 ]]; then
        if [[ "$platform" = arm ]]; then suffix=androideabi; fi
        core="compact-android-$platform"
        if [[ ! -e "$cache/$core" ]]; then
            if [[ ! -f "$cache/xray-src.tar.gz" ]];then
                curl -fsSL --retry 2 "https://codeload.github.com/XTLS/Xray-core/tar.gz/$commit" -o "$cache/xray-src.tar.gz"
            fi
            grep -F "  xray-src.tar.gz" third_party/checksums | (cd "$cache" && sha256sum -c -)
            src=$(mktemp -d)
            tar xzf "$cache/xray-src.tar.gz" -C "$src"
            (
                cd "$src/Xray-core-$commit"
                export GOOS=android GOARCH=$platform CGO_ENABLED=1 CC="$toolchain/${target}-linux-${suffix}26-clang"
                if [[ "$platform" = arm ]]; then export GOARM=7; fi
                go build -gcflags=all=-l -buildmode=pie -buildvcs=false -trimpath -mod=readonly -ldflags="-s -w -buildid= -checklinkname=0 -extldflags=-Wl,--pack-dyn-relocs=android -X github.com/xtls/xray-core/core.build=cb0b20e" -o "$cache/$core" ./main
            )
            rm -rf -- "$src"
        fi
        grep -F "  $core" third_party/checksums | (cd "$cache" && sha256sum -c -)
        cp "$cache/$core" "$dir/libdfvcore.so"
    else
        file="Xray-android-$platform.zip"
        if [[ ! -f "$cache/$file" ]];then
            curl -fsSL --retry 2 "https://github.com/XTLS/Xray-core/releases/download/v26.12.22/$file" -o "$cache/$file.part"
            mv "$cache/$file.part" "$cache/$file"
        fi
        grep -F "  $file" third_party/checksums | (cd "$cache" && sha256sum -c -)
        unzip -p "$cache/$file" xray > "$dir/libdfvcore.so"
    fi
    "$toolchain/${target}-linux-${suffix}26-clang" -std=c11 -O2 -Werror -Wall -fPIE -pie -Wl,-z,max-page-size=16384,-z,relro,-z,now -s jni/launch.c -o "$dir/libdfvlaunch.so"
done
