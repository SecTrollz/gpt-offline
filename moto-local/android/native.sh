#!/usr/bin/env bash
# Run on Linux x86-64. Use the pinned compiler and source revisions in CI.
set -euo pipefail
cd "$(dirname "$0")"
ndk="${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME to NDK r28c}"
sources="${NATIVE_SOURCES:-$PWD/build/sources}"
out="${NATIVE_BUILD:-$PWD/build/native}"
checkout() {
    local dir="$sources/$1"
    if [[ ! -d "$dir/.git" ]]; then
        git clone --quiet --depth 1 --branch "$3" "https://github.com/$2.git" "$dir"
    fi
    test "$(git -C "$dir" rev-parse HEAD)" = "$4"
}
checkout llama.cpp ggml-org/llama.cpp b9100 2e97c5f96f9fe2bb26f794a348e05d7a1c74baa1
checkout vulkan KhronosGroup/Vulkan-Headers v1.4.321 2cd90f9d20df57eac214c148f3aed885372ddcfe
checkout spirv KhronosGroup/SPIRV-Headers vulkan-sdk-1.4.321.0 2a611a970fdbc41ac2e3e328802aed9985352dca
cmake -S app/src/main/cpp -B "$out" -G Ninja -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-31 -DANDROID_STL=c++_static \
    -DGGML_NATIVE=OFF -DLLAMA_DIR="$sources/llama.cpp" \
    -DSPIRV_INCLUDE="$sources/spirv/include" -DVulkan_INCLUDE_DIR="$sources/vulkan/include" \
    -DVulkan_GLSLC_EXECUTABLE="$ndk/shader-tools/linux-x86_64/glslc"
cmake --build "$out" --target moto --parallel "${JOBS:-3}"
dest=app/src/main/jniLibs/arm64-v8a/libmoto.so
mkdir -p "$(dirname "$dest")"
"$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" -o "$dest" "$out/libmoto.so"
