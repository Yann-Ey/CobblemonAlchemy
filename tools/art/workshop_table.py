#!/usr/bin/env python3
"""Dessine la table de l'atelier (textures/gui/workshop.png) à partir de tuiles 16x16 faites ici.

Aucune texture de Minecraft ou de Cobblemon n'est copiée. Planche 512x256 :
- la table en (0, 0), 384x240, soit 24x15 tuiles ;
- le contour de la Poké Ball, en blanc, en (400, 0), 96x96 (le jeu le teinte) ;
- les huit badges de Kanto en (400, 112), 11x11 chacun, tous les 12 pixels.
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

# Du plus sombre au plus clair, comme les planches du jeu : peu de couleurs, pas de dégradé.
TABLE = ((62, 40, 24), (94, 63, 38), (108, 73, 44), (119, 82, 50), (134, 95, 60))
RIM = ((38, 24, 14), (58, 37, 22), (67, 43, 25), (76, 50, 30), (92, 62, 38))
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
    """Une tuile de planches : deux lames de 8 pixels, veines courtes, joint sombre, une coupe décalée par lame."""
    tile = Image.new("RGBA", (T, T))
    for board in range(2):
        base = rng.choice((2, 2, 3))
        cut = rng.choice((None, None, None, None, None, 3, 12))
        for row in range(8):
            y, x = board * 8 + row, 0
            while x < T:
                run = rng.randint(3, 8)
                tone = base + rng.choice((0, 0, 0, -1, 1))
                for i in range(x, min(T, x + run)):
                    shade = 0 if row == 7 else 4 if row == 0 else max(1, min(4, tone))
                    paint(tile, i, y, tones[0 if i == cut and row < 7 else shade])
                x += run
        if cut is not None:
            for nail in (cut - 2, cut + 2):
                paint(tile, nail, board * 8 + 3, tones[0])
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


def ball(img, x0, y0, rng):
    """Grande Poké Ball peinte sur le bois ; la peinture est usée, on voit les planches dessous."""
    colors = {"top": (172, 44, 34), "bottom": (170, 152, 126), "button": (120, 102, 82)}
    worn = {(rng.randrange(48), rng.randrange(48)) for _ in range(190)}
    for y in range(96):
        for x in range(96):
            part = ball_part(x, y)
            if part is None:
                continue
            if part == "line":
                edge = ball_part(max(0, x - 1), max(0, y - 1)) != "line"
                paint(img, x0 + x, y0 + y, (92, 64, 40) if edge else DARK)
            elif part == "button" or (x // 2, y // 2) not in worn:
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
    ball(sheet, *BALL, rng)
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

    for y in range(96):
        for x in range(96):
            if ball_part(x, y) == "line":
                paint(sheet, 400 + x, y, (255, 255, 255))
    for i, (tones, art) in enumerate(BADGE_ART):
        for y, row in enumerate(art.split("|")):
            for x, c in enumerate(row[:11]):
                if c != ".":
                    paint(sheet, 400 + i * 12 + x, 112 + y, (24, 18, 16) if c == "0" else tones[int(c) - 1])
                    # Le creux vide du badge, sur le rebord.
                    paint(sheet, BADGES[0] + i * 13 + x, BADGES[1] + y, DARK if c == "0" else (34, 22, 14))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(OUT)


if __name__ == "__main__":
    main()
