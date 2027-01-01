#!/usr/bin/env python3
"""Generate Android launcher artwork. Requires Pillow and DejaVu Sans Bold."""

import argparse
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / 'app/shared/src/androidMain/res'
TV = ROOT / 'app/android/src/izukoTv'
BACKGROUND = (23, 29, 32)


def avatar():
    image = Image.open(ROOT / 'branding/avatar.png').convert('RGBA')
    # Only remove dark pixels connected to the outside; the eyes stay opaque.
    dark = image.convert('RGB').point(lambda v: 255 if v < 65 else 0)
    red, green, blue = dark.split()
    outside = ImageChops.darker(ImageChops.darker(red, green), blue)
    ImageDraw.floodfill(outside, (0, 0), 128)
    alpha = outside.point(lambda v: 0 if v == 128 else 255)
    image.putalpha(alpha)
    return image.crop(alpha.getbbox())


def place(image, size, box, background=(0, 0, 0, 0)):
    canvas = Image.new('RGBA', size, background)
    artwork = image.copy()
    artwork.thumbnail((box[2] - box[0], box[3] - box[1]), Image.Resampling.LANCZOS)
    canvas.alpha_composite(artwork, (box[0] + (box[2] - box[0] - artwork.width) // 2,
                                     box[1] + (box[3] - box[1] - artwork.height) // 2))
    return canvas


def card(image, size, font_path):
    width, height = size
    margin = round(width * 0.07)
    icon_width = round(width * 0.34)
    gap = round(width * 0.05)
    canvas = place(image, size, (margin, margin, margin + icon_width, height - margin),
                   BACKGROUND + (255,))
    draw = ImageDraw.Draw(canvas)
    text_x = margin + icon_width + gap
    # Measure ink bounds, including bearings, before drawing the complete name.
    for font_size in range(round(height * 0.25), 0, -1):
        font = ImageFont.truetype(str(font_path), font_size)
        left, top, right, bottom = draw.textbbox((0, 0), 'Animated', font=font)
        if right - left <= width - margin - text_x:
            break
    draw.text((text_x - left, (height - bottom + top) // 2 - top),
              'Animated', font=font, fill=(237, 249, 255, 255))
    return canvas.convert('RGB')


def generate(font_path):
    image = avatar()
    # 108dp at 4x. The circular safe area has a diameter of 66dp.
    foreground = place(image, (432, 432), (84, 84, 348, 348))
    # Fit all visible pixels inside the circle, including bow and hair tips.
    mask = Image.new('L', (432, 432))
    ImageDraw.Draw(mask).ellipse((84, 84, 347, 347), fill=255)
    while ImageChops.subtract(foreground.getchannel('A'), mask).getbbox():
        bounds = foreground.getchannel('A').getbbox()
        width = bounds[2] - bounds[0] - 2
        height = bounds[3] - bounds[1] - 2
        foreground = place(image, (432, 432),
                           ((432 - width) // 2, (432 - height) // 2,
                            (432 + width) // 2, (432 + height) // 2))
    monochrome = Image.new('RGBA', foreground.size, (255, 255, 255, 0))
    monochrome.putalpha(foreground.getchannel('A'))
    outputs = {
        RES / 'drawable-nodpi/ic_launcher_foreground.png': foreground,
        RES / 'drawable-nodpi/ic_launcher_monochrome.png': monochrome,
        TV / 'res/drawable-nodpi/tv_banner.png': card(image, (640, 360), font_path),
        TV / 'assets/tv_launcher.png': card(image, (640, 412), font_path),
    }
    # Legacy icons use the visible viewport rather than the adaptive overscan.
    for density, size in [('mdpi', 48), ('hdpi', 72), ('xhdpi', 96),
                          ('xxhdpi', 144), ('xxxhdpi', 192)]:
        padding = round(size * 0.1)
        outputs[RES / f'mipmap-{density}/ic_launcher.png'] = place(
            image, (size, size), (padding, padding, size - padding, size - padding),
            BACKGROUND + (255,)).convert('RGB')
    return outputs


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--font', type=Path,
                        default=Path('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'))
    parser.add_argument('--check', action='store_true', help='Check committed images without writing')
    parser.add_argument('--preview', type=Path, help='Save a contact sheet outside the repository')
    args = parser.parse_args()
    outputs = generate(args.font)
    for path, expected in outputs.items():
        if args.check:
            with Image.open(path) as actual:
                if actual.mode != expected.mode or actual.size != expected.size or actual.tobytes() != expected.tobytes():
                    raise SystemExit(f'Artwork differs: {path.relative_to(ROOT)}')
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            expected.save(path, optimize=True)
    if args.preview:
        preview = Image.new('RGB', (960, 780), (42, 46, 49))
        foreground = outputs[RES / 'drawable-nodpi/ic_launcher_foreground.png']
        for index, shape in enumerate(['circle', 'rounded', 'square']):
            icon = Image.new('RGBA', foreground.size, BACKGROUND + (255,))
            icon.alpha_composite(foreground)
            icon = icon.crop((72, 72, 360, 360)).resize((240, 240), Image.Resampling.LANCZOS)
            mask = Image.new('L', icon.size)
            draw = ImageDraw.Draw(mask)
            if shape == 'circle':
                draw.ellipse((0, 0, 239, 239), fill=255)
            else:
                draw.rounded_rectangle((0, 0, 239, 239), radius=48 if shape == 'rounded' else 0, fill=255)
            preview.paste(icon, (40 + index * 320, 24), mask)
        preview.paste(outputs[TV / 'res/drawable-nodpi/tv_banner.png'], (0, 288))
        preview.paste(outputs[TV / 'assets/tv_launcher.png'].resize((320, 206)), (640, 288))
        for index, density in enumerate(['mdpi', 'hdpi', 'xhdpi', 'xxhdpi', 'xxxhdpi']):
            preview.paste(outputs[RES / f'mipmap-{density}/ic_launcher.png'], (24 + index * 190, 570))
        args.preview.parent.mkdir(parents=True, exist_ok=True)
        preview.save(args.preview)
    print(f'{"Checked" if args.check else "Generated"} {len(outputs)} launcher assets')


if __name__ == '__main__':
    main()
