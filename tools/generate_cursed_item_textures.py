"""Generate original 64x64 RiverCraft item icons using only the Python standard library."""
from pathlib import Path
import math
import random
import struct
import zlib

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "src/main/resources/assets/rivercraft/textures/item"
SIZE = 64
RNG = random.Random(725)


def rgb(value):
    value = value.lstrip("#")
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4))


class Icon:
    def __init__(self):
        self.pixels = [(0, 0, 0, 0)] * (SIZE * SIZE)

    def set(self, x, y, color):
        x, y = int(x), int(y)
        if 0 <= x < SIZE and 0 <= y < SIZE:
            if isinstance(color, str):
                color = rgb(color)
            self.pixels[y * SIZE + x] = (*color[:3], 255 if len(color) < 4 else color[3])

    def mask(self, cells, palette, outline="#11151d", light=(-.7, -.8), texture=.07):
        cells = set(cells)
        if not cells:
            return
        colors = [rgb(c) for c in palette]
        xs = [p[0] for p in cells]
        ys = [p[1] for p in cells]
        x0, x1, y0, y1 = min(xs), max(xs), min(ys), max(ys)
        w, h = max(1, x1 - x0), max(1, y1 - y0)
        border = set()
        for x, y in cells:
            for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1), (-1, -1), (1, -1), (-1, 1), (1, 1)):
                if (x + dx, y + dy) not in cells:
                    border.add((x + dx, y + dy))
        for x, y in border:
            self.set(x, y, outline)
        for x, y in cells:
            nx, ny = (x - x0) / w, (y - y0) / h
            illumination = .50 + .20 * (-nx * light[0] - ny * light[1])
            illumination += (RNG.random() - .5) * texture
            index = max(0, min(len(colors) - 1, int(illumination * len(colors))))
            self.set(x, y, colors[index])

    def poly(self, points, palette, outline="#11151d", texture=.07):
        cells = set()
        for y in range(SIZE):
            for x in range(SIZE):
                inside = False
                j = len(points) - 1
                for i, (xi, yi) in enumerate(points):
                    xj, yj = points[j]
                    if (yi > y + .5) != (yj > y + .5):
                        cross = (xj - xi) * (y + .5 - yi) / (yj - yi) + xi
                        if x + .5 < cross:
                            inside = not inside
                    j = i
                if inside:
                    cells.add((x, y))
        self.mask(cells, palette, outline, texture=texture)

    def ellipse(self, cx, cy, rx, ry, palette, outline="#11151d", texture=.05):
        cells = {(x, y) for y in range(SIZE) for x in range(SIZE)
                 if ((x + .5 - cx) / rx) ** 2 + ((y + .5 - cy) / ry) ** 2 <= 1}
        self.mask(cells, palette, outline, texture=texture)

    def line(self, points, color, width=1, outline=None):
        if outline:
            self.line(points, outline, width + 2)
        for a, b in zip(points, points[1:]):
            dx, dy = b[0] - a[0], b[1] - a[1]
            steps = max(1, int(max(abs(dx), abs(dy)) * 3))
            for i in range(steps + 1):
                x, y = a[0] + dx * i / steps, a[1] + dy * i / steps
                r = width / 2
                for yy in range(math.floor(y - r), math.ceil(y + r) + 1):
                    for xx in range(math.floor(x - r), math.ceil(x + r) + 1):
                        if (xx - x) ** 2 + (yy - y) ** 2 <= max(.65, r * r):
                            self.set(xx, yy, color)

    def rect(self, x0, y0, x1, y1, palette, outline="#11151d"):
        self.poly([(x0, y0), (x1, y0), (x1, y1), (x0, y1)], palette, outline)

    def sparkle(self, x, y, color="#d9ffff"):
        self.line([(x - 3, y), (x + 3, y)], color)
        self.line([(x, y - 3), (x, y + 3)], color)
        self.set(x, y, "#ffffff")

    def save(self, name):
        path = OUT / (name + ".png")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(encode_png(self.pixels))


def encode_png(pixels, width=SIZE, height=SIZE):
    raw = b"".join(b"\x00" + b"".join(bytes(pixels[y * width + x]) for x in range(width))
                   for y in range(height))
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def raw_metal():
    i = Icon()
    dark = ["#241e2b", "#44303e", "#65414c", "#8a5960", "#b47b73"]
    i.poly([(7, 40), (11, 27), (21, 21), (30, 28), (29, 43), (17, 50)], dark)
    i.poly([(24, 33), (30, 16), (42, 12), (51, 24), (47, 39), (34, 45)], dark)
    i.poly([(20, 47), (32, 34), (47, 37), (56, 48), (44, 55), (27, 55)], dark)
    i.line([(12, 36), (20, 31), (25, 35), (30, 28)], "#a75b67", 2)
    i.line([(31, 27), (38, 22), (43, 25), (48, 22)], "#c4827b", 2)
    i.line([(28, 48), (37, 42), (45, 46), (51, 44)], "#774355", 2)
    i.line([(15, 28), (20, 26)], "#77a9a0", 2)
    i.line([(35, 17), (40, 16)], "#9bc2ae", 2)
    i.sparkle(43, 29, "#e6b99b")
    return i


def ingot():
    i = Icon()
    i.poly([(8, 39), (18, 24), (48, 18), (57, 30), (48, 45), (17, 51)],
           ["#211b2b", "#3a2a3e", "#604151", "#8e6269", "#c39282"])
    i.poly([(18, 24), (48, 18), (53, 25), (23, 32)], ["#66515d", "#a27b79", "#d2ad91"])
    i.poly([(8, 39), (23, 32), (53, 25), (57, 30), (48, 38), (17, 45)], ["#36273b", "#604152", "#9c6b70"])
    i.poly([(17, 45), (48, 38), (48, 45), (17, 51)], ["#221c2c", "#443044", "#674450"])
    i.line([(24, 37), (29, 34), (35, 36), (41, 31), (46, 32)], "#79c5bd", 1)
    i.line([(22, 28), (43, 24)], "#eed0a5", 1)
    i.sparkle(48, 23, "#f3d8b4")
    return i


def ghost_fiber():
    i = Icon()
    strands = [
        ([(18, 53), (13, 42), (20, 29), (18, 14), (24, 8)], "#7fb9b0"),
        ([(25, 55), (22, 43), (29, 31), (26, 17), (32, 7)], "#b7e2cf"),
        ([(33, 55), (37, 43), (31, 30), (38, 17), (40, 10)], "#d0ead6"),
        ([(40, 54), (46, 43), (38, 31), (44, 23), (47, 13)], "#8ac8bd"),
        ([(47, 51), (50, 39), (43, 31), (49, 22)], "#609b9c"),
    ]
    for points, color in strands:
        i.line(points, color, 3, "#18272d")
        i.line([(x - 1, y - 1) for x, y in points], "#d2f0dc", 1)
    i.line([(17, 33), (25, 37), (38, 36), (45, 31)], "#a77743", 5, "#251e24")
    i.line([(18, 32), (26, 35), (38, 34), (44, 30)], "#e0b86d", 2)
    i.line([(29, 35), (23, 41), (18, 40)], "#c59354", 2, "#251e24")
    i.line([(37, 35), (43, 41), (49, 40)], "#c59354", 2, "#251e24")
    i.sparkle(33, 15, "#bffff2")
    return i


def lunar_resin():
    i = Icon()
    i.poly([(24, 9), (42, 9), (43, 19), (49, 28), (49, 46), (43, 54), (21, 54), (15, 46), (15, 29), (22, 19)],
           ["#20313a", "#35545b", "#588487", "#a0c6b5"])
    i.poly([(19, 31), (26, 25), (40, 25), (46, 32), (45, 46), (40, 50), (24, 50), (19, 45)],
           ["#5c382b", "#9c6039", "#d99a4e", "#f1c66c", "#ffe5a1"])
    i.rect(23, 7, 43, 16, ["#51362b", "#8f6344", "#c09460", "#dfb97b"])
    i.line([(24, 18), (42, 18)], "#a4d3c2", 2)
    i.line([(20, 28), (20, 43), (24, 48)], "#d1f0d2", 2)
    i.line([(43, 31), (43, 39)], "#fff0ad", 2)
    i.ellipse(33, 38, 6, 7, ["#d17e3c", "#f4be5d", "#fff0a5"], outline="#a56637")
    i.ellipse(35, 35, 4, 5, ["#f4be5d", "#ffe493", "#fff4bd"], outline="#f4be5d")
    i.sparkle(27, 29, "#fff2b3")
    return i


def ocean_crystal():
    i = Icon()
    colors = ["#153043", "#1f586b", "#2c8b99", "#62c5c3", "#b3eee0"]
    i.poly([(8, 47), (12, 29), (20, 22), (26, 38), (23, 53)], colors)
    i.poly([(32, 50), (38, 26), (47, 18), (54, 37), (49, 52)], colors)
    i.poly([(19, 50), (20, 20), (31, 7), (40, 20), (38, 49), (30, 57)], colors)
    i.poly([(31, 7), (31, 43), (38, 49), (40, 20)], ["#276779", "#3ea6ad", "#8ce1d3"])
    i.poly([(20, 20), (31, 7), (29, 42), (19, 50)], ["#337f91", "#69c6c4", "#c2f5df"])
    i.line([(24, 21), (26, 36)], "#d7fff0", 2)
    i.line([(43, 28), (46, 24)], "#b9f5e6", 2)
    i.sparkle(44, 14, "#a9fff0")
    return i


def ancient_scale():
    i = Icon()
    i.poly([(32, 6), (45, 12), (54, 25), (51, 40), (41, 52), (31, 58), (19, 50), (10, 37), (10, 23), (20, 11)],
           ["#172c30", "#29494a", "#477067", "#7a9b77", "#b4bd8c"])
    i.poly([(32, 10), (44, 17), (48, 29), (42, 42), (31, 52), (22, 42), (17, 29), (21, 17)],
           ["#284347", "#466c62", "#71947a", "#abc194"])
    i.line([(32, 11), (32, 48)], "#c0a46a", 3, "#273132")
    i.line([(31, 19), (23, 25), (20, 34)], "#96b58e", 2)
    i.line([(34, 24), (42, 29), (44, 36)], "#304e4b", 2)
    i.line([(22, 41), (29, 45)], "#d0cf9c", 1)
    i.line([(42, 17), (47, 24)], "#cfbe83", 2)
    i.sparkle(24, 18, "#e2dbad")
    return i


def oceanite_heart():
    i = Icon()
    i.poly([(32, 56), (12, 36), (8, 23), (13, 12), (24, 9), (32, 17), (40, 9), (51, 12), (56, 23), (52, 36)],
           ["#241b39", "#44305c", "#684579", "#9a6596", "#d39cba"])
    i.poly([(32, 48), (18, 33), (15, 22), (21, 16), (29, 20), (32, 26), (36, 19), (45, 16), (49, 24), (45, 34)],
           ["#4b3269", "#78508c", "#aa76a6", "#e0afd0"])
    i.poly([(32, 27), (38, 34), (32, 45), (26, 34)], ["#5758a0", "#7f8fc1", "#b5e1d5", "#e4f5d8"])
    for points in ([(12, 14), (20, 9), (27, 13)], [(37, 13), (44, 9), (52, 14)], [(10, 31), (15, 39)], [(54, 31), (49, 39)]):
        i.line(points, "#c4995e", 3, "#382736")
    i.line([(19, 20), (17, 25)], "#f1c8df", 2)
    i.sparkle(40, 24, "#e6fff1")
    return i


def astral_pearl():
    i = Icon()
    i.poly([(8, 44), (17, 35), (26, 38), (32, 45), (39, 37), (48, 35), (57, 44), (47, 53), (33, 56), (18, 53)],
           ["#382d39", "#65515a", "#9c7c68", "#c8a77d", "#e4c894"])
    i.ellipse(32, 29, 19, 19, ["#596a85", "#8f9eb1", "#c1d5ce", "#e5e7d2", "#fff6df"], texture=.025)
    i.ellipse(26, 23, 7, 6, ["#b8d9dc", "#e2f1e5", "#fff9e8"], outline="#c7ddd8", texture=0)
    i.line([(23, 38), (31, 42), (39, 39)], "#c28fa8", 2)
    i.line([(19, 29), (20, 35)], "#a8d5d5", 2)
    i.line([(14, 47), (23, 50), (32, 51)], "#f0d89e", 2)
    i.sparkle(44, 17, "#effff2")
    return i


def drowned_gold():
    i = Icon()
    gold = ["#493a2b", "#82633b", "#b58b49", "#dfba69", "#f4dda0"]
    i.ellipse(23, 42, 15, 10, gold)
    i.rect(9, 33, 38, 43, ["#55412d", "#8e6a3b", "#c69b52"])
    i.ellipse(23, 33, 15, 10, gold)
    i.ellipse(41, 30, 14, 17, gold)
    i.ellipse(41, 30, 10, 13, ["#6f5737", "#b28a4b", "#ddba6b"], outline="#6c5234")
    i.line([(41, 20), (41, 40)], "#8b6b3f", 2)
    i.line([(35, 25), (46, 25)], "#8b6b3f", 2)
    i.line([(36, 35), (45, 35)], "#f1d385", 1)
    i.poly([(12, 28), (17, 24), (21, 27), (18, 31)], ["#356660", "#61998a", "#a5c1a0"], outline="#253b39")
    i.ellipse(47, 40, 4, 3, ["#385a50", "#6d9273", "#b0b98d"], outline="#263b37")
    i.sparkle(29, 27, "#fff0b2")
    return i


def siren_silk():
    i = Icon()
    cloth = ["#24394b", "#3d6678", "#6796a2", "#a4c6bd", "#e0dfc4"]
    i.poly([(12, 15), (26, 9), (48, 16), (51, 26), (42, 33), (49, 43), (42, 55), (20, 50), (10, 39), (18, 29)], cloth)
    i.poly([(12, 15), (26, 9), (48, 16), (40, 22), (22, 20)], ["#6a929a", "#a9c6bb", "#e7e1c3"])
    i.poly([(18, 29), (31, 24), (42, 33), (33, 39), (49, 43), (42, 55), (32, 45), (20, 50), (10, 39)], cloth)
    i.line([(16, 17), (26, 14), (40, 18)], "#f0e5bd", 2)
    i.line([(16, 36), (24, 31), (32, 34), (39, 40)], "#b9e1d3", 2)
    i.line([(24, 46), (32, 41), (40, 47)], "#d1b66d", 2)
    for x, y in ((22, 49), (27, 51), (36, 53), (41, 52)):
        i.line([(x, y), (x - 1, y + 4)], "#a7cbc0", 1)
    i.sparkle(44, 24, "#eaffdf")
    return i


def storm_salt():
    i = Icon()
    i.poly([(15, 27), (25, 22), (43, 24), (51, 32), (48, 51), (37, 57), (19, 53), (11, 43)],
           ["#282b39", "#424351", "#64616a", "#938375", "#b5a18a"])
    i.ellipse(32, 28, 18, 8, ["#313847", "#607582", "#a9c3bd"], outline="#171c27")
    salt = ["#557382", "#88a8b1", "#c1dbd4", "#edf0d9", "#ffffff"]
    for pts in ([(18, 27), (21, 14), (27, 9), (30, 25)], [(27, 26), (34, 10), (40, 15), (39, 28)],
                [(36, 28), (45, 17), (49, 28)], [(10, 45), (14, 37), (19, 43), (17, 49)],
                [(45, 51), (51, 42), (56, 48), (53, 53)]):
        i.poly(pts, salt)
    i.line([(17, 32), (26, 36), (40, 35), (48, 30)], "#c09a5e", 3, "#302731")
    i.line([(34, 13), (30, 20), (35, 20), (31, 26)], "#ffffff", 1)
    i.sparkle(48, 13, "#cffff5")
    return i


def leviathan_bone():
    i = Icon()
    bone = ["#514c45", "#877e68", "#b8ad8b", "#ddd3aa", "#f2e9c8"]
    i.line([(17, 49), (22, 38), (29, 28), (38, 20), (45, 17)], "#d5c99f", 8, "#272a2d")
    i.ellipse(14, 49, 7, 8, bone)
    i.ellipse(22, 52, 7, 6, bone)
    i.ellipse(45, 14, 8, 7, bone)
    i.ellipse(51, 20, 6, 7, bone)
    i.line([(20, 42), (25, 37), (24, 32)], "#746d5a", 2)
    i.line([(33, 26), (36, 30), (42, 27)], "#756e5d", 2)
    i.line([(27, 34), (31, 35), (34, 31)], "#4d8d83", 2)
    i.line([(37, 20), (39, 24)], "#f4eac5", 2)
    i.line([(17, 45), (23, 48)], "#a37c48", 3)
    i.sparkle(47, 10, "#fff4d4")
    return i


def midnight_corsair():
    i = Icon()
    # Three dark sails and a long, gold-trimmed galleon hull.
    i.line([(20, 10), (20, 43)], "#6f513b", 3, "#151821")
    i.line([(34, 6), (34, 43)], "#876344", 3, "#151821")
    i.line([(47, 12), (47, 42)], "#6f513b", 3, "#151821")
    sail = ["#171b28", "#292c3c", "#414253", "#666070"]
    i.poly([(7, 16), (19, 12), (19, 28), (10, 26)], sail)
    i.poly([(22, 10), (33, 7), (33, 28), (23, 25)], sail)
    i.poly([(36, 10), (46, 14), (45, 28), (36, 25)], sail)
    i.poly([(48, 18), (57, 23), (50, 33), (48, 29)], sail)
    for y, x0, x1 in ((15, 7, 20), (10, 21, 34), (13, 35, 47), (22, 47, 57)):
        i.line([(x0, y), (x1, y)], "#b28b54", 1)
    i.line([(7, 16), (34, 6), (57, 23)], "#8f8064", 1)
    i.poly([(4, 38), (15, 34), (51, 34), (59, 39), (52, 51), (19, 55), (9, 48)],
           ["#171b24", "#292c34", "#454148", "#6b5450"])
    i.poly([(9, 40), (55, 38), (51, 44), (14, 47)], ["#574431", "#a37b45", "#d0a65c"])
    i.poly([(13, 33), (22, 29), (34, 32), (34, 38), (14, 40)], ["#282b35", "#49454b", "#756054"])
    for x in (20, 29, 39, 48):
        i.rect(x, 42, x + 3, 45, ["#111720", "#45616a"], outline="#151820")
    i.line([(12, 49), (25, 52), (47, 48)], "#bf9456", 2)
    i.sparkle(52, 35, "#eed89b")
    return i


GENERATORS = {
    "raw_abyssal_metal": raw_metal,
    "abyssal_ingot": ingot,
    "ghost_fiber": ghost_fiber,
    "lunar_resin": lunar_resin,
    "ocean_crystal": ocean_crystal,
    "ancient_scale": ancient_scale,
    "oceanite_heart": oceanite_heart,
    "astral_pearl": astral_pearl,
    "drowned_gold": drowned_gold,
    "siren_silk": siren_silk,
    "storm_salt": storm_salt,
    "leviathan_bone": leviathan_bone,
    "midnight_corsair": midnight_corsair,
}


def main():
    for name, generator in GENERATORS.items():
        generator().save(name)
    # A nearest-neighbour contact sheet is only a development preview, not a mod asset.
    scale, columns = 3, 4
    rows = math.ceil(len(GENERATORS) / columns)
    sheet = [(20, 23, 31, 255)] * (columns * SIZE * scale * rows * SIZE * scale)
    width = columns * SIZE * scale
    for index, name in enumerate(GENERATORS):
        data = (OUT / (name + ".png")).read_bytes()
        # Decode our own non-interlaced RGBA output.
        pos, compressed = 8, bytearray()
        while pos < len(data):
            size = struct.unpack(">I", data[pos:pos + 4])[0]
            kind = data[pos + 4:pos + 8]
            payload = data[pos + 8:pos + 8 + size]
            if kind == b"IDAT":
                compressed.extend(payload)
            pos += size + 12
        raw = zlib.decompress(compressed)
        ox, oy = index % columns * SIZE * scale, index // columns * SIZE * scale
        for y in range(SIZE):
            row = raw[y * (SIZE * 4 + 1) + 1:(y + 1) * (SIZE * 4 + 1)]
            for x in range(SIZE):
                color = tuple(row[x * 4:x * 4 + 4])
                for dy in range(scale):
                    for dx in range(scale):
                        px, py = ox + x * scale + dx, oy + y * scale + dy
                        if color[3]:
                            sheet[py * width + px] = color
    preview = ROOT / "build/cursed_item_textures_preview.png"
    preview.parent.mkdir(parents=True, exist_ok=True)
    preview.write_bytes(encode_png(sheet, width, rows * SIZE * scale))
    print(f"Generated {len(GENERATORS)} icons; preview: {preview}")


if __name__ == "__main__":
    main()
