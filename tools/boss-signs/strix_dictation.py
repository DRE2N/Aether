"""Draws the signs of the Dictation, the trial of Strix in the library, with their item models and their font.

Every sign has its own silhouette, colour and brightness, so that they can be told apart from across the hall and without
seeing colours. Needs nothing but Python: python tools/boss-signs/strix_dictation.py [folder for a large preview]
"""
import json
import math
import struct
import sys
import zlib
from pathlib import Path

SIZE = 32
FINE = 4
ASSETS = Path(__file__).parents[2] / "src/main/pack/assets/aether"
OUTLINE = (18, 14, 26, 255)
CLEAR = (0, 0, 0, 0)


def polygon(points):
    def inside(x, y):
        hit = False
        for (ax, ay), (bx, by) in zip(points, points[1:] + points[:1]):
            if (ay > y) != (by > y) and x < (bx - ax) * (y - ay) / (by - ay) + ax:
                hit = not hit
        return hit
    return inside


def circle(cx, cy, r):
    return lambda x, y: math.hypot(x - cx, y - cy) <= r


def box(x0, y0, x1, y1):
    return lambda x, y: x0 <= x <= x1 and y0 <= y <= y1


def any_of(*shapes):
    return lambda x, y: any(shape(x, y) for shape in shapes)


def without(shape, *holes):
    return lambda x, y: shape(x, y) and not any(hole(x, y) for hole in holes)


def star():
    return polygon([(16 + r * math.sin(i * math.pi / 5), 17 - r * math.cos(i * math.pi / 5)) for i in range(10) for r in [14 if i % 2 == 0 else 6.2]])


def heart():
    def inside(x, y):
        u, v = (x - 16) / 11.4, (18 - y) / 11.4
        return (u * u + v * v - 1) ** 3 - u * u * v ** 3 <= 0
    return inside


def leaf():
    # Two arcs that meet in points, turned by 45 degrees, with a stalk and a vein.
    def inside(x, y):
        along, across = ((x - 17) - (y - 15)) / math.sqrt(2), ((x - 17) + (y - 15)) / math.sqrt(2)
        if -19 <= along <= -12:
            return abs(across) <= 1.3
        return abs(along) <= 14 and abs(across) <= 8.2 * math.cos(along / 14 * math.pi / 2) ** .75 and not (abs(across) <= .75 and along < 7)
    return inside


SIGNS = {
    "moon": ((238, 242, 250), without(circle(15, 16, 13), circle(21.5, 13, 10.5))),
    "star": ((255, 214, 64), star()),
    "heart": ((222, 48, 58), heart()),
    "leaf": ((82, 178, 74), leaf()),
    "key": ((176, 104, 255), any_of(without(circle(16, 9.5, 7.5), circle(16, 9.5, 3.2)), box(14, 16, 18, 30), box(18, 21, 23.5, 24), box(18, 26.5, 23.5, 29.5))),
    "hourglass": ((240, 132, 40), any_of(box(5, 2.5, 27, 6.5), box(5, 25.5, 27, 29.5), polygon([(7.5, 6), (24.5, 6), (17.6, 16), (24.5, 26), (7.5, 26), (14.4, 16)]))),
    # Stands for a step that nobody has taken yet.
    "blank": ((120, 138, 168), without(circle(16, 16, 7), circle(16, 16, 3.6))),
}


def draw(colour, shape):
    solid = [[sum(shape(x + (i + .5) / FINE, y + (j + .5) / FINE) for i in range(FINE) for j in range(FINE)) * 2 >= FINE * FINE for x in range(SIZE)] for y in range(SIZE)]

    def at(x, y):
        return 0 <= x < SIZE and 0 <= y < SIZE and solid[y][x]
    rows = []
    for y in range(SIZE):
        row = []
        for x in range(SIZE):
            if not at(x, y):
                near = any(at(x + i, y + j) for i in (-1, 0, 1) for j in (-1, 0, 1))
                row.append(OUTLINE if near else CLEAR)
                continue
            light = 1.0
            if not at(x - 1, y - 1) or not at(x, y - 1):
                light = 1.3
            elif not at(x + 1, y + 1) or not at(x, y + 1):
                light = .74
            row.append(tuple(min(255, round(part * light + (18 if light > 1 else 0))) for part in colour) + (255,))
        rows.append(row)
    return rows


def png(path, rows):
    def chunk(name, data):
        return struct.pack(">I", len(data)) + name + data + struct.pack(">I", zlib.crc32(name + data))
    raw = b"".join(b"\0" + bytes(part for pixel in row for part in pixel) for row in rows)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">2I5B", len(rows[0]), len(rows), 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def write(path, content):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(content, indent=2) + "\n", encoding="utf-8", newline="\n")


def main():
    drawn, providers = {}, []
    for number, (name, (colour, shape)) in enumerate(SIGNS.items()):
        file = f"strix_dictation_{name}"
        drawn[name] = draw(colour, shape)
        png(ASSETS / f"textures/item/{file}.png", drawn[name])
        write(ASSETS / f"models/item/{file}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"aether:item/{file}"}})
        write(ASSETS / f"items/{file}.json", {"model": {"type": "minecraft:model", "model": f"aether:item/{file}"}})
        providers.append({"type": "bitmap", "file": f"aether:item/{file}.png", "height": 10, "ascent": 8, "chars": [chr(0xE700 + number)]})
    write(ASSETS / "font/strix_dictation.json", {"providers": providers})
    if len(sys.argv) > 1:
        # On the dark wood of the library, large and as small as they are from the other side of the hall.
        wall, rows = (46, 32, 22, 255), []
        for y in range(SIZE * 6):
            rows.append([pixel if pixel[3] else wall for sign in drawn.values() for x in range(SIZE * 6) for pixel in [sign[y // 6][x // 6]]])
        for y in range(SIZE):
            line = [pixel if pixel[3] else wall for sign in drawn.values() for pixel in sign[y]]
            rows.append(line + [wall] * (len(rows[0]) - len(line)))
        png(Path(sys.argv[1]) / "strix_dictation_signs.png", rows)


main()
