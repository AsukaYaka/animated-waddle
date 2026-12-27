# Android 6 原生库

兼容构建使用本地 Maven 版本 `0.2.0-izuko8-android6.2`。常规构建直接用仓库里的 `0.2.0-izuko8`。两者共用 Java 绑定。

在 Linux 上准备 NDK r27c、Python 3.9+、binutils 和 patchelf 0.18+。在仓库根目录执行以下命令，然后再运行带 `-Pani.android.legacy=true` 的 Gradle 任务。Actions 的 [android6-native](../../../../.github/actions/android6-native/action.yml) 步骤会自动完成准备。

```bash
python3 torrent/anitorrent/native/android6compat/build.py --ndk "$ANDROID_HOME/ndk/27.2.12479018"
```

脚本以 [原生库重编步骤](../README.md) 生成的基础 AAR 为输入，为 armeabi-v7a、arm64-v8a、x86 和 x86_64 分别编译 API 23 兼容库。它给每个架构的 `libanitorrent.so` 和 `libtorrent-rasterbar.so` 添加对 `libandroid6compat.so` 的动态依赖，只清除三个兼容符号的版本约束。输出的 AAR 与 POM 放在同一目录，AAR 由 Git 忽略。更新基础 AAR、脚本或 C 文件后需重新生成。

Android 6 通过 `SIOCGIFCONF` 和 `/proc/net/if_inet6` 读取 IPv4 和可用的 IPv6 地址。Android 7 起使用系统的 `getifaddrs` 与 `freeifaddrs`。写盘检查函数使用 NDK 定义的 `off_t`。CI 校验动态依赖、兼容符号和最终 APK 里的各架构原生库。

```bash
python3 torrent/anitorrent/native/android6compat/build.py --verify-apks app/android/build/outputs/apk/defaultTv/release
```
