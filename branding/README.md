# Android 图标

`avatar.png` 是用户提供的原始头像。Android 自适应前景、单色图标、Android 6/7 图标、标准 TV 横幅和雷鸟桌面卡片均由这张原图生成。

安装 Pillow 和 DejaVu Sans Bold 后，在仓库根目录运行：

```sh
python3 scripts/generate-app-icons.py
python3 scripts/generate-app-icons.py --check
```

`--font` 可指定 DejaVuSans-Bold.ttf 路径。像素检查需要与生成资源时使用相同的字体和 Pillow 版本（13.0.0）。`--preview <路径>` 可导出桌面蒙版和电视卡片预览，预览应放在仓库外。

Android 8 及以上使用 108dp 画布，自适应前景和单色图标均放在直径 66dp 的圆形安全区内。Android 6/7 使用五种密度的 `mipmap-*/ic_launcher.png`，头像直接适配可见画布。TV 横幅尺寸为 640×360，雷鸟桌面卡片为 640×412；名称按实际字体边界测量，四周保留边距。
