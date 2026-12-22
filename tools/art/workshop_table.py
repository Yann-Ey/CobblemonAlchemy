#!/usr/bin/env python3
"""Dessine la table de l'atelier (textures/gui/workshop.png) à partir de tuiles 16x16 faites ici.

Aucune texture de Minecraft ou de Cobblemon n'est copiée. Planche 512x256 :
- la table en (0, 0), 384x240, soit 24x15 tuiles ;
- les huit badges de Kanto en (400, 112), 11x11 chacun, tous les 12 pixels ;
- le cadenas en (400, 128), 16x16, et sa petite version en (420, 128), 7x8.
Les positions sont reprises dans WorkshopScreen : changer l'une oblige à changer l'autre.
"""
import random
from pathlib import Path

from PIL import Image

T = 16
COLS, ROWS = 24, 15
BALL = (80, 32)
DRAWER_COL = 15
SLOTS, SLOT_COLS, SLOT_ROWS = (246, 40), 6, 10
SEARCH = (246, 22, 108, 14)
TEAM = (74, 200)
BADGES = (142, 3)
OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/cobblemonalchemy/textures/gui/workshop.png"

# Joint, veine, fond, arête claire : quatre couleurs proches, le bois doit rester discret derrière les éléments.
TABLE = ((74, 49, 30), (100, 68, 42), (108, 74, 46), (117, 82, 52))
RIM = ((44, 28, 17), (62, 40, 24), (68, 44, 27), (76, 50, 31))
IRON = ((30, 31, 36), (62, 64, 71), (86, 89, 97), (122, 126, 134), (168, 172, 180))
INK, DARK = (32, 20, 13), (18, 11, 7)

PIKACHU = """
.#............#.
.##..........##.
.###........###.
..##........##..
..#.#......#.#..
...#.######.#...
...##......##...
...#........#...
..#..#....#..#..
..#..#....#..#..
..#....##....#..
..#.#......#.#..
..#...#..#...#..
...#...##...#...
....########....
................"""
UNOWN = """
.......##.......
.......##.......
......#..#......
.....######.....
....#......#....
...#..####..#...
...#.#....#.#...
...#.#.##.#.#...
...#.#.##.#.#...
...#.#....#.#...
...#..####..#...
....#......#....
.....######.....
....##....##....
...##......##...
..##........##.."""
PAW = """
.#..#..#
.#..#..#
........
..####..
.######.
.######.
..####.."""
CORNER = """
0000000000000000
0444444444444430
0433333333333310
0433333333333310
0433300000033310
0433055555503310
0430555555550310
0430550000550310
0430000660000310
0430660000660310
0430666666660310
0433066666603310
0433300000033310
0433333333333310
0311111111111110
0000000000000000"""
PADLOCK = """
................
.....000000.....
....04444440....
...0440000440...
...040....040...
...040....040...
..000000000000..
..022222222210..
..021111111130..
..021110011130..
..021110011130..
..021111011130..
..021110011130..
..011111111130..
..033333333330..
..000000000000.."""
SMALL_PADLOCK = """
..000..
.04440.
.04040.
0000000
0221130
0210130
0111130
0000000"""
PADLOCK_COLORS = {"0": (24, 15, 10), "1": (228, 166, 42), "2": (255, 224, 122), "3": (168, 104, 28), "4": (190, 194, 202)}
# Pierre, Cascade, Foudre, Prisme, Âme, Marais, Volcan, Terre : (clair, moyen, foncé) puis le dessin.
BADGE_ART = (
    (((190, 188, 184), (146, 142, 138), (98, 94, 92)), "...00000...|..0111220..|.011112220.|01111222230|01112222330|01122223330|01222233330|.022233330.|..0223330..|...00000...|..........."),
    (((176, 226, 255), (74, 154, 232), (34, 88, 168)), ".....0.....|....010....|....010....|...01220...|..0112220..|..0122220..|.012222330.|.012223330.|.022233330.|..0333330..|...00000..."),
    (((255, 236, 130), (246, 164, 44), (178, 92, 22)), ".....0.....|..0.010.0..|.010111010.|..0112220..|.011222230.|01122222330|.012222330.|..0222330..|.020333030.|..0.030.0..|.....0....."),
    (((250, 160, 176), (112, 206, 108), (70, 120, 214)), "....000....|...01110...|.000111000.|01101110330|01112223330|01112223330|.000222000.|..0222220..|..0220220..|..0200020..|...0...0..."),
    (((255, 176, 206), (232, 84, 142), (158, 38, 88)), ".000...000.|01110.02220|01111022220|01111222230|01112222230|.011222230.|..0122230..|...02230...|....030....|.....0.....|..........."),
    (((255, 240, 160), (228, 182, 58), (156, 112, 26)), "...00000...|..0111110..|.011222220.|01122222230|01220002330|01220002330|01220002330|.022222330.|..0233330..|...00000...|..........."),
    (((255, 190, 96), (228, 78, 40), (148, 32, 22)), ".....0.....|....010....|.0..0110.0.|0100111020.|01101112220|01112122230|01121112230|.012111230.|.022112330.|..0222330..|...00000..."),
    (((168, 226, 132), (84, 164, 76), (40, 98, 50)), "........00.|......00120|....0011220|...01112230|..011122230|..01122230.|.01112230..|.0122230...|.012330....|010000.....|00........."),
)


def paint(img, x, y, color):
    img.putpixel((x, y), tuple(color[:3]) + (255,))


def planks(tones, rng):
    """Une tuile de bois calme : une seule planche de 16 pixels, un joint sombre en bas, une ou deux veines à peine visibles."""
    tile = Image.new("RGBA", (T, T), tones[2] + (255,))
    for x in range(T):
        paint(tile, x, 0, tones[3])
        paint(tile, x, T - 1, tones[0])
    for y in rng.sample((4, 7, 10, 12), rng.choice((0, 0, 1))):
        start, length = rng.randint(0, 6), rng.randint(6, 10)
        for x in range(start, start + length):
            paint(tile, x, y, tones[1])
    return tile


def carve(img, art, x0, y0):
    """Gravure au couteau : trait sombre, et l'arête du dessous qui accroche la lumière."""
    rows = art.strip("\n").split("\n")
    on = {(x, y) for y, row in enumerate(rows) for x, c in enumerate(row) if c == "#"}
    for x, y in on:
        if (x, y + 1) not in on:
            paint(img, x0 + x, y0 + y + 1, (150, 108, 70))
    for x, y in on:
        paint(img, x0 + x, y0 + y, (44, 27, 16))


def ball_part(x, y):
    """Partie de la Poké Ball 96x96 au pixel (x, y) : contour, bande, bouton, haut, bas, ou None en dehors."""
    dx, dy = x - 47.5, y - 47.5
    d = (dx * dx + dy * dy) ** .5
    if d > 48:
        return None
    if d > 45:
        return "line"
    if d < 13:
        return "button"
    if d < 16:
        return "line"
    if abs(dy) < 2:
        return "line"
    return "top" if dy < 0 else "bottom"


def ball(img, x0, y0):
    """Grande Poké Ball peinte sur le bois, au contour blanc (choix de Yann) ; on devine les joints des planches dessous."""
    colors = {"top": (172, 44, 34), "bottom": (170, 152, 126), "button": (120, 102, 82)}
    for y in range(96):
        for x in range(96):
            part = ball_part(x, y)
            if part is None:
                continue
            if part == "line":
                paint(img, x0 + x, y0 + y, (240, 234, 222))
            else:
                wood = img.getpixel((x0 + x, y0 + y))
                light = sum(wood[:3]) / sum(TABLE[2])
                paint(img, x0 + x, y0 + y, [min(255, int(c * (.45 + .55 * light))) for c in colors[part]])


def recess(img, x0, y0, w, h):
    """Creux dans le bois, comme une case d'inventaire : bord sombre en haut à gauche, clair en bas à droite."""
    for y in range(h):
        for x in range(w):
            color = DARK if x == 0 or y == 0 else (112, 76, 46) if x == w - 1 or y == h - 1 else INK
            paint(img, x0 + x, y0 + y, color)


def socket(img, x0, y0):
    """Emplacement d'une Poké Ball, comme sur la machine de soin du Centre Pokémon."""
    recess(img, x0, y0, 18, 18)
    # Fond plus clair que les cases du tiroir : l'ombre des Pokémon doit s'y voir.
    for y in range(1, 17):
        for x in range(1, 17):
            paint(img, x0 + x, y0 + y, (92, 64, 41))
    for y in range(12):
        for x in range(12):
            d = ((x - 5.5) ** 2 + (y - 5.5) ** 2) ** .5
            if 5 < d <= 6.2 or (y == 6 and d < 5) or d < 1.6:
                paint(img, x0 + 3 + x, y0 + 3 + y, (70, 47, 29))


def corner():
    tile = Image.new("RGBA", (T, T))
    colors = {"0": IRON[0], "1": IRON[1], "3": IRON[2], "4": IRON[3], "5": (196, 48, 38), "6": (226, 222, 212)}
    for y, row in enumerate(CORNER.strip("\n").split("\n")):
        for x, c in enumerate(row):
            paint(tile, x, y, colors[c])
    return tile


def main():
    rng = random.Random(25)
    sheet = Image.new("RGBA", (512, 256))
    table_tiles = [planks(TABLE, rng) for _ in range(12)]
    rim_tiles = [planks(RIM, rng) for _ in range(8)]
    for row in range(ROWS):
        for col in range(COLS):
            rim = row in (0, ROWS - 1) or col in (0, COLS - 1)
            side = col in (0, COLS - 1) and 0 < row < ROWS - 1
            tile = rng.choice(rim_tiles if rim or col >= DRAWER_COL else table_tiles)
            sheet.paste(tile.rotate(90) if side else tile, (col * T, row * T))
    # Une seule coupe par rangée de la table, décalée d'une rangée à l'autre.
    for row, col in enumerate((5, 11, 3, 8, 13, 5, 10, 2, 12, 6, 4, 9, 13), start=1):
        for y in range(T - 1):
            paint(sheet, col * T, row * T + y, TABLE[0])
    w, h = COLS * T, ROWS * T
    # Le rebord dépasse : arête claire dehors, ombre portée sur la table.
    for x in range(w):
        paint(sheet, x, 0, DARK), paint(sheet, x, h - 1, DARK), paint(sheet, x, 1, (118, 82, 50))
        if T <= x < w - T:
            paint(sheet, x, T - 1, DARK), paint(sheet, x, h - T, DARK)
    for y in range(h):
        paint(sheet, 0, y, DARK), paint(sheet, w - 1, y, DARK)
        if T <= y < h - T:
            paint(sheet, T - 1, y, DARK), paint(sheet, w - T, y, DARK)
            paint(sheet, DRAWER_COL * T, y, DARK), paint(sheet, DRAWER_COL * T + 1, y, (118, 82, 50))
    for y in range(T, T + 3):
        for x in range(T, DRAWER_COL * T):
            paint(sheet, x, y, [int(c * .62) for c in sheet.getpixel((x, y))[:3]])
    ball(sheet, *BALL)
    carve(sheet, PIKACHU, 26, 24)
    carve(sheet, UNOWN, 218, 178)
    for x, y in ((22, 176), (36, 186), (24, 200), (40, 210)):
        carve(sheet, PAW, x, y)
    recess(sheet, *SEARCH)
    for i in range(SLOT_COLS * SLOT_ROWS):
        recess(sheet, SLOTS[0] + i % SLOT_COLS * 18, SLOTS[1] + i // SLOT_COLS * 18, 18, 18)
    for i in range(6):
        socket(sheet, TEAM[0] + i * 18, TEAM[1])
    for x in (0, w - T):
        for y in (0, h - T):
            sheet.paste(corner(), (x, y))

    for i, (tones, art) in enumerate(BADGE_ART):
        for y, row in enumerate(art.split("|")):
            for x, c in enumerate(row[:11]):
                if c != ".":
                    paint(sheet, 400 + i * 12 + x, 112 + y, (24, 18, 16) if c == "0" else tones[int(c) - 1])
                    # Le creux vide du badge, sur le rebord.
                    paint(sheet, BADGES[0] + i * 13 + x, BADGES[1] + y, DARK if c == "0" else (34, 22, 14))
    for art, x0 in ((PADLOCK, 400), (SMALL_PADLOCK, 420)):
        for y, row in enumerate(art.strip("\n").split("\n")):
            for x, c in enumerate(row):
                if c != ".":
                    paint(sheet, x0 + x, 128 + y, PADLOCK_COLORS[c])
    OUT.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(OUT)


if __name__ == "__main__":
    main()
