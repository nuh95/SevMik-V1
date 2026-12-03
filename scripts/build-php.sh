#!/usr/bin/env bash
# Cross-compile PHP CLI (dengan built-in web server) untuk Android arm64 -> app/src/main/jniLibs/arm64-v8a/libphp.so
set -euo pipefail
PHP_VERSION="${PHP_VERSION:-8.3.14}"
API="${ANDROID_API:-24}"
NDK="${ANDROID_NDK_LATEST_HOME:-${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}}"
[ -d "$NDK" ] || { echo "NDK tidak ditemukan (set ANDROID_NDK_HOME)"; exit 1; }
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$ROOT/build-php"; OUT="$ROOT/app/src/main/jniLibs/arm64-v8a"
TC="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
TARGET=aarch64-linux-android

mkdir -p "$WORK" "$OUT"; cd "$WORK"
if [ ! -d "php-$PHP_VERSION" ]; then
  curl -fsSL -o php.tar.xz "https://www.php.net/distributions/php-$PHP_VERSION.tar.xz" \
   || curl -fsSL -o php.tar.xz "https://museum.php.net/php8/php-$PHP_VERSION.tar.xz"
  tar xf php.tar.xz
fi
cd "php-$PHP_VERSION"

export CC="$TC/${TARGET}${API}-clang" CXX="$TC/${TARGET}${API}-clang++"
export AR="$TC/llvm-ar" RANLIB="$TC/llvm-ranlib" STRIP="$TC/llvm-strip" NM="$TC/llvm-nm"
export CFLAGS="-Os -fPIE -fPIC -DANDROID" LDFLAGS="-pie"

# nilai cache untuk uji yang butuh menjalankan program (tidak bisa saat cross-compile)
./configure --host=$TARGET --build="$(gcc -dumpmachine)" \
  --disable-all --enable-cli --disable-cgi --disable-phpdbg --disable-phpdbg-webhelper \
  --enable-session --enable-ctype --enable-filter --enable-tokenizer \
  --without-pcre-jit --disable-fiber-asm --without-pear --without-valgrind \
  --disable-opcache --disable-opcache-jit \
  ac_cv_func_getaddrinfo=yes ac_cv_c_bigendian_php=no \
  ac_cv_func_dlopen=yes php_cv_have_cmsghdr=yes

make -j"$(nproc)" cli
"$STRIP" -o "$OUT/libphp.so" sapi/cli/php
file "$OUT/libphp.so"
ls -la "$OUT/libphp.so"
