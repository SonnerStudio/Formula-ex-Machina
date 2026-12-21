#!/usr/bin/env python3
"""Erzeugt App-Icon und Hero-Bild fuer den Android-Build, falls sie fehlen.
Reine Standardbibliothek, damit der Quellcode ohne Binärdateien im
Repository baubar bleibt. Das Hero-Bild kommt aus assets/hero.jpg des
Repositories (oder ../repo/assets/hero.jpg in der lokalen Arbeitskopie).
"""
import math
import os
import shutil
import struct
import zlib

ANDROID = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ANDROID, "app/src/main/res")


def write_png(path, width, height, pixels):
    def chunk(tag, data):
        c = struct.pack(">I", len(data)) + tag + data
        return c + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
    raw = b"".join(b"\x00" + bytes(pixels[y * width * 3:(y + 1) * width * 3])
                   for y in range(height))
    png = (b"\x89PNG\r\n\x1a\n"
           + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
           + chunk(b"IDAT", zlib.compress(raw))
           + chunk(b"IEND", b""))
    with open(path, "wb") as f:
        f.write(png)


def make_icon(path, size=192):
    bg = (2, 6, 23)
    gold = (255, 215, 0)
    blue = (10, 132, 255)
    cx = cy = size / 2
    electrons = []
    for angle in (0, 60, 120):
        a = math.radians(angle)
        t = math.radians(50)
        x = math.cos(t) * size * 0.40
        y = math.sin(t) * size * 0.16
        electrons.append((cx + x * math.cos(a) - y * math.sin(a),
                          cy + x * math.sin(a) + y * math.cos(a)))
    pixels = bytearray(size * size * 3)
    for py in range(size):
        for px in range(size):
            color = bg
            dx, dy = px - cx, py - cy
            # Atom-Bahnen (drei Ellipsen)
            for angle in (0, 60, 120):
                a = math.radians(angle)
                xr = dx * math.cos(a) + dy * math.sin(a)
                yr = -dx * math.sin(a) + dy * math.cos(a)
                v = (xr / (size * 0.40)) ** 2 + (yr / (size * 0.16)) ** 2
                if abs(v - 1) < 0.055:
                    color = blue
            # Elektronen und Kern in Gold
            for ex, ey in electrons:
                if (px - ex) ** 2 + (py - ey) ** 2 < (size * 0.045) ** 2:
                    color = gold
            if dx * dx + dy * dy < (size * 0.085) ** 2:
                color = gold
            i = (py * size + px) * 3
            pixels[i:i + 3] = bytes(color)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    write_png(path, size, size, pixels)


def make_hero(path):
    candidates = [
        os.path.join(ANDROID, "..", "assets", "hero.jpg"),
        os.path.join(ANDROID, "..", "repo", "assets", "hero.jpg"),
    ]
    for src in candidates:
        if os.path.exists(src):
            os.makedirs(os.path.dirname(path), exist_ok=True)
            try:
                from PIL import Image
                img = Image.open(src).convert("RGB")
                img.thumbnail((960, 540))
                img.save(path, quality=82)
            except ImportError:
                shutil.copyfile(src, path)
            return True
    return False


if __name__ == "__main__":
    icon = os.path.join(RES, "mipmap-xxxhdpi/ic_launcher.png")
    hero = os.path.join(RES, "drawable-nodpi/hero.jpg")
    if not os.path.exists(icon):
        make_icon(icon)
        print("Icon erzeugt:", icon)
    if not os.path.exists(hero):
        if make_hero(hero):
            print("Hero-Bild erzeugt:", hero)
        else:
            print("WARNUNG: assets/hero.jpg nicht gefunden, Hero-Bild fehlt")
