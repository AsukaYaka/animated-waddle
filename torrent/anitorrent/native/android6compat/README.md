# Android 6 (API 23) bionic 兼容库 `libandroid6compat.so`

`0.2.0-izuko8` 的原生库按 API 24 编译，引用了 Android 6 的 bionic C 库 (`/system/lib/libc.so`) 里还没有的符号：
`getifaddrs`、`freeifaddrs`（API 24 加入）与 `__pwrite_chk`（FORTIFY_SOURCE）。在 Android 6 上加载
`libanitorrent.so` 会直接报 `UnsatisfiedLinkError: cannot locate symbol "getifaddrs"`。

`android6compat.c` 提供这三个符号的兼容实现（网卡枚举走 `socket`/`ioctl(SIOCGIFCONF)`，写盘走 bionic 原生 `pwrite`），
只依赖 `libc.so`。

## 重新生成 `0.2.0-izuko8-android6` AAR

```bash
# 编译 (freestanding, 不依赖 glibc 头/库; 链接 Android API 23 的 libc.so)
arm-linux-gnueabihf-gcc -c -O2 -fno-stack-protector -ffreestanding -fno-builtin \
  -march=armv7-a -mfloat-abi=softfp -o android6compat.o android6compat.c
arm-linux-gnueabihf-ld -shared -soname libandroid6compat.so -o libandroid6compat.so android6compat.o android-libc.so

# 在 0.2.0-izuko8 AAR 的 armeabi-v7a 两个 .so 中加入 DT_NEEDED, 并把 libandroid6compat.so 放进同一 jni 目录
patchelf --add-needed libandroid6compat.so jni/armeabi-v7a/libtorrent-rasterbar.so
patchelf --add-needed libandroid6compat.so jni/armeabi-v7a/libanitorrent.so
```

打包与版本替换规则见 `build-logic/src/main/kotlin/anitorrentNative.kt`：只在 `-Pani.android.legacy=true` 构建时使用
`0.2.0-izuko8-android6`，正式包仍用 `0.2.0-izuko8`。
