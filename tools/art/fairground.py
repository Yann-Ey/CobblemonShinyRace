#!/usr/bin/env python3
"""Dessine la planche « fête foraine » de l'interface (textures/gui/fairground.png).

Direction artistique commune aux mods de Yann : tout est dessiné ici, aucune texture de Minecraft,
de Cobblemon ou de Pokémon n'est copiée. Pour un autre mod : changer MASCOT_HAT et CLOTH.
Les positions sont reprises dans FairGui : changer l'une oblige à changer l'autre.

Planche 256x256 :
- (0, 0) 64x64 planches claires, (64, 0) 64x64 planches sombres ;
- (128, 0) et (148, 0) 18x26 : bandes du store (couleur du mod, crème) ;
- (168, 0) 20x28 mascotte avec son chapeau ; (192, 0) 17x17 mascotte nue ;
- (0, 64) 13x13 étincelle de shiny ; (16, 64) 9x9 étoile ; (28, 64) 3x15 chaîne ; (32, 64) 7x10 éclair.
"""
import random
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/cobblemonshinyrace/textures/gui/fairground.png"

INK = (24, 15, 10)
LIGHT_WOOD = ((62, 40, 24), (94, 63, 38), (108, 73, 44), (119, 82, 50), (134, 95, 60))
DARK_WOOD = ((38, 24, 14), (58, 37, 22), (67, 43, 25), (76, 50, 30), (92, 62, 38))
CLOTH = (0x42, 0x57, 0xA8)
CREAM = (0xF0, 0xE4, 0xC8)
RED = (0xD8, 0x38, 0x2C)
BONE = (0xF2, 0xEE, 0xE4)
WHITE = (255, 255, 255)
CHEEK = (0xF0, 0x8A, 0x8A)

SPARKLE = """
......0......
.....010.....
.....010.....
....01110....
..001121100..
.01112221110.
..001121100..
....01110....
.....010..0..
.....010.010.
......0.01210
.........010.
..........0.."""
STAR = """
....0....
...010...
...010...
000112000
.0111120.
..01120..
..01020..
.010.010.
.00...00."""
BOLT = """
...0000
..0110.
..0110.
.01100.
.011110
.000120
..0120.
..020..
.020...
.00...."""
MASCOT_HAT = """
.......0.......
......010......
......010......
...00011100....
...011111110...
....0111110....
....0110110....
...0110.0110...
...000...000..."""
GOLDS = {"0": INK, "1": (0xFF, 0xD8, 0x4A), "2": (0xE8, 0x9A, 0x2C)}
SPARKS = {"0": INK, "1": (0xFF, 0xD8, 0x4A), "2": (0xFF, 0xFB, 0xE0)}


def shade(color, factor):
    return tuple(max(0, min(255, int(v * factor))) for v in color)


def rect(img, x, y, w, h, color):
    if w > 0 and h > 0:
        img.paste(color + (255,), (x, y, x + w, y + h))


def sprite(art, colors=GOLDS):
    rows = art.strip("\n").split("\n")
    img = Image.new("RGBA", (max(map(len, rows)), len(rows)))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c in colors:
                img.putpixel((x, y), colors[c] + (255,))
    return img


def planks(tones, rng):
    """Une tuile 16x16 de planches : deux lames, veines courtes, joint sombre, coupes décalées et clous."""
    tile = Image.new("RGBA", (16, 16))
    for board in range(2):
        base = rng.choice((2, 2, 3))
        cut = rng.choice((None, None, None, None, None, 3, 12))
        for row in range(8):
            y, x = board * 8 + row, 0
            while x < 16:
                run = rng.randint(3, 8)
                tone = base + rng.choice((0, 0, 0, -1, 1))
                for i in range(x, min(16, x + run)):
                    level = 0 if row == 7 else 4 if row == 0 else max(1, min(4, tone))
                    rect(tile, i, y, 1, 1, tones[0 if i == cut and row < 7 else level])
                x += run
        if cut is not None:
            for nail in (cut - 2, cut + 2):
                rect(tile, nail, board * 8 + 3, 1, 1, tones[0])
    return tile


def wood(tones, seed):
    rng = random.Random(seed)
    img = Image.new("RGBA", (64, 64))
    for y in range(0, 64, 16):
        for x in range(0, 64, 16):
            img.paste(planks(tones, rng), (x, y))
    return img


def awning(color):
    """Une bande de store : toile, ourlet sombre et feston arrondi."""
    img = Image.new("RGBA", (18, 26))
    rect(img, 0, 0, 18, 19, color)
    rect(img, 0, 0, 18, 1, INK)
    rect(img, 0, 1, 18, 2, shade(color, 1.15))
    rect(img, 0, 16, 18, 3, shade(color, .8))
    rect(img, 17, 1, 1, 18, shade(color, .86))
    for k, inset in enumerate((0, 0, 0, 1, 2, 4)):
        rect(img, inset, 19 + k, 18 - 2 * inset, 1, shade(color, .95 if k < 4 else .75))
        rect(img, inset, 19 + k, 1, 1, INK)
        rect(img, 17 - inset, 19 + k, 1, 1, INK)
    rect(img, 4, 25, 10, 1, INK)
    return img


def ball():
    r = 8
    n = 2 * r + 1
    img = Image.new("RGBA", (n, n))
    for y in range(n):
        for x in range(n):
            dx, dy = x - r, y - r
            d = dx * dx + dy * dy
            if d > (r + .4) ** 2:
                continue
            if d > (r - .7) ** 2 or dy in (-1, 0):
                color = INK
            elif dy < 0:
                color = shade(RED, 1.3) if dx < -2 and dy < -4 else shade(RED, .75) if dx > r - 4 or dy > -2 else RED
            else:
                color = (0xB9, 0xB4, 0xAE) if dy > r - 3 or dx > r - 4 else BONE
            rect(img, x, y, 1, 1, color)
    rect(img, r - 2, r - 3, 5, 4, INK)
    rect(img, r - 1, r - 2, 3, 2, BONE)
    return img


def mascot():
    img = ball()
    for eye in (4, 11):
        rect(img, eye, 10, 2, 3, INK)
        rect(img, eye, 10, 1, 1, WHITE)
    rect(img, 8, 12, 1, 1, INK)
    for cheek in (2, 13):
        rect(img, cheek, 12, 2, 1, CHEEK)
    return img


def chain():
    img = Image.new("RGBA", (3, 15))
    dark, mid, light = (62, 64, 71), (122, 126, 134), (168, 172, 180)
    for y in range(15):
        if y % 5 in (0, 3):
            rect(img, 0, y, 3, 1, dark)
        elif y % 5 in (1, 2):
            rect(img, 0, y, 1, 1, mid)
            rect(img, 2, y, 1, 1, dark)
        else:
            rect(img, 1, y, 1, 1, light)
    return img


def main():
    sheet = Image.new("RGBA", (256, 256))
    sheet.paste(wood(LIGHT_WOOD, 11), (0, 0))
    sheet.paste(wood(DARK_WOOD, 8), (64, 0))
    sheet.paste(awning(CLOTH), (128, 0))
    sheet.paste(awning(CREAM), (148, 0))
    sheet.paste(mascot(), (169, 11))
    sheet.alpha_composite(sprite(MASCOT_HAT), (171, 4))
    sheet.paste(mascot(), (192, 0))
    sheet.paste(sprite(SPARKLE, SPARKS), (0, 64))
    sheet.paste(sprite(STAR), (16, 64))
    sheet.paste(chain(), (28, 64))
    sheet.paste(sprite(BOLT), (32, 64))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(OUT)


if __name__ == "__main__":
    main()
