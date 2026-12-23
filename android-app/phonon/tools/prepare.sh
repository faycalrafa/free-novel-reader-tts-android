#!/usr/bin/env bash
# What: fills android-app/phonon/prebuilt with the built-in model, its voices and licences, and the
#       native Phonon libraries for arm64-v8a and x86_64.
# Why:  these files are too large for git and are needed before the APK can be built.
# Inputs: the xn-ptts source and the model APK pinned below; Rust (cargo), the Android NDK
#       (ANDROID_NDK_HOME), git, curl, unzip.
# Usage: prepare.sh [--work DIR]
set -euo pipefail

XN_REPO=https://github.com/gradium-ai/xn-ptts.git
XN_COMMIT=111e57a8d63a8a2a58b00f5731e824ecca0e766b
MODEL_APK_URL=https://github.com/OnjLouis/phononAndroid/releases/download/v2.0.9/Phonon-Android-2.0.9.apk
MODEL_APK_SHA256=2a4e4011d9e37a795191b6cd495f729418184206ae3c8d622ac3f7be35681783

SCRIPT=$(readlink -f "${BASH_SOURCE[0]}")
MODULE=$(dirname "$(dirname "$SCRIPT")")
OUT=$MODULE/prebuilt
WORK=$MODULE/build/prepare

while [ $# -gt 0 ]; do
  case $1 in
    --work) WORK=${2:?--work needs a folder}; shift 2 ;;
    *) echo "usage: prepare.sh [--work DIR]" >&2; exit 2 ;;
  esac
done

STAMP=$(sha256sum "$SCRIPT" | cut -d' ' -f1)
if [ -f "$OUT/.stamp" ] && [ "$(cat "$OUT/.stamp")" = "$STAMP" ]; then
  echo "prebuilt is up to date"
  exit 0
fi

mkdir -p "$WORK"
WORK=$(cd "$WORK" && pwd)
rm -rf "$OUT"
mkdir -p "$OUT/assets/model/voices" "$OUT/assets/licenses" "$OUT/jniLibs"

# a. Runtime source
SRC=$WORK/xn-ptts
if [ "$(git -C "$SRC" rev-parse HEAD 2>/dev/null || true)" != "$XN_COMMIT" ]; then
  rm -rf "$SRC"
  git init -q "$SRC"
  git -C "$SRC" fetch -q --depth 1 "$XN_REPO" "$XN_COMMIT"
  git -C "$SRC" checkout -q FETCH_HEAD
fi

# b. Models. They live in this APK because the original is gated on Hugging Face; the licence
#    allows non-commercial copies.
APK=$WORK/model.apk
if ! echo "$MODEL_APK_SHA256  $APK" | sha256sum -c --status 2>/dev/null; then
  curl -fL --retry 3 -o "$APK" "$MODEL_APK_URL"
fi
echo "$MODEL_APK_SHA256  $APK" | sha256sum -c --quiet
UNPACKED=$(mktemp -d "$WORK/apk.XXXXXX")
trap 'rm -rf "$UNPACKED"' EXIT
unzip -q "$APK" 'assets/model/*' 'assets/Licenses/*' -d "$UNPACKED"
MODEL=$UNPACKED/assets/model

# c. Quantize
GGUF=$OUT/assets/model/model.q8.gguf
(
  cd "$SRC"
  cargo build --release -p ptts --example quantize
  cargo run --release -p ptts --example quantize -- \
    "$MODEL/model.safetensors" "$GGUF" --quant q8 --no-mimi-encoder --force-bf16
)
if [ "$(stat -c %s "$GGUF")" -lt 60000000 ]; then
  echo "quantized model is too small" >&2
  exit 1
fi

# d. Assets
cp "$MODEL/config.json" "$MODEL/tokenizer.json" "$OUT/assets/model/"
find "$MODEL/voices" -name '*.safetensors' ! -name default.safetensors \
  -exec cp -t "$OUT/assets/model/voices" {} +
cp "$UNPACKED"/assets/Licenses/* "$OUT/assets/licenses/"
(cd "$OUT/assets/model" && find . -type f -print0 | LC_ALL=C sort -z | xargs -0 sha256sum) |
  sha256sum | cut -c1-16 > "$OUT/assets/model-id.txt"

# e. Native libraries, with the flags of upstream android/build.sh
rustup target add aarch64-linux-android x86_64-linux-android
command -v cargo-ndk >/dev/null || cargo install cargo-ndk --version 4.1.2 --locked
COMMON="-C strip=symbols -C link-arg=-Wl,-z,max-page-size=16384"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS="$COMMON -C target-cpu=generic -C target-feature=+dotprod,+fp16"
export CARGO_TARGET_X86_64_LINUX_ANDROID_RUSTFLAGS="$COMMON -C target-cpu=x86-64"
# Either of these would take precedence over the flags above and drop them.
unset RUSTFLAGS CARGO_ENCODED_RUSTFLAGS
(cd "$SRC" && cargo ndk -t arm64-v8a -t x86_64 -o "$OUT/jniLibs" build --release -p ptts-ffi)

# A second arm64 library for phones without the dotprod and fp16 instructions.
(
  cd "$SRC"
  export CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS="$COMMON -C target-cpu=generic"
  CARGO_TARGET_DIR=$WORK/target-base cargo ndk -t arm64-v8a build --release -p ptts-ffi
)
cp "$WORK/target-base/aarch64-linux-android/release/libptts_ffi.so" \
  "$OUT/jniLibs/arm64-v8a/libptts_ffi_base.so"
find "$OUT/jniLibs" -type f ! -name 'libptts_ffi*.so' -delete

# f. Stamp
echo "$STAMP" > "$OUT/.stamp"
du -sh "$OUT/assets/model" "$OUT"/jniLibs/*/*.so
