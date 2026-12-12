#!/usr/bin/env python3
"""生成 D2UP 启动图标（各密度 ic_launcher / ic_launcher_round）。"""
import pathlib

from PIL import Image, ImageDraw, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"


def gradient(size):
    img = Image.new("RGBA", (size, size))
    top, bottom = (99, 102, 241), (124, 58, 237)
    px = img.load()
    for y in range(size):
        for x in range(size):
            t = (x + y) / (2 * size)
            px[x, y] = tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3)) + (255,)
    return img


def draw(size, round_shape):
    scale = 4
    big = size * scale
    bg = gradient(big)
    mask = Image.new("L", (big, big), 0)
    md = ImageDraw.Draw(mask)
    if round_shape:
        md.ellipse((0, 0, big - 1, big - 1), fill=255)
    else:
        md.rounded_rectangle((0, 0, big - 1, big - 1), radius=int(big * 0.22), fill=255)
    out = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    out.paste(bg, (0, 0), mask)
    d = ImageDraw.Draw(out)
    # 上升箭头
    cx = big * 0.5
    d.polygon([(cx, big * 0.16), (cx + big * 0.17, big * 0.36), (cx - big * 0.17, big * 0.36)],
              fill=(255, 214, 102, 255))
    d.rectangle((cx - big * 0.06, big * 0.35, cx + big * 0.06, big * 0.47), fill=(255, 214, 102, 255))
    font = ImageFont.truetype(FONT, int(big * 0.3))
    text = "D2UP"
    font = ImageFont.truetype(FONT, int(big * 0.26))
    box = d.textbbox((0, 0), text, font=font)
    w, h = box[2] - box[0], box[3] - box[1]
    d.text(((big - w) / 2 - box[0], big * 0.56 - box[1]), text, font=font, fill=(255, 255, 255, 255))
    return out.resize((size, size), Image.LANCZOS)


def main():
    for density, size in SIZES.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        draw(size, False).save(folder / "ic_launcher.png")
        draw(size, True).save(folder / "ic_launcher_round.png")
    print("icons written")


if __name__ == "__main__":
    main()
