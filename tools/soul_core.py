"""Draw the Soul Core sprite strip and an enlarged preview of the same loop."""
from math import sin, cos, tau
from pathlib import Path

from PIL import Image, ImageDraw


def crystal(t):
    a = tau * t / 16
    image = Image.new("RGBA", (32, 32))
    draw = ImageDraw.Draw(image)

    def poly(color, *pts):
        draw.polygon(pts, "#" + color)

    def line(color, *pts):
        draw.line(pts, "#" + color)

    # Cut amethyst, with a dark rim and a translucent-looking central facet.
    poly("110d27", (15, 0), (16, 0), (27, 8), (29, 19), (25, 25),
         (16, 31), (15, 31), (6, 25), (2, 19), (4, 8))
    for side in range(2):
        def facet(left, right, *pts):
            poly(right if side else left, *((31-x if side else x, y) for x, y in pts))

        facet("9858ef", "5923a7", (15, 1), (5, 9), (3, 19), (7, 24), (15, 30))
        facet("db98ff", "9043ec", (15, 1), (5, 9), (10, 8))
        facet("6130bb", "36196a", (15, 2), (10, 8), (15, 5))
        facet("b676ff", "753beb", (5, 9), (10, 8), (6, 14), (3, 19))
        facet("502992", "361967", (6, 10), (10, 8), (7, 13))
        facet("321966", "261253", (3, 19), (7, 15), (10, 24))
        facet("7836cf", "8141ed", (4, 20), (7, 24), (13, 27), (10, 23))
        facet("3a1c77", "4c219e", (8, 24), (15, 26), (15, 30))
        facet("a95afb", "ba76ff", (11, 25), (15, 27), (15, 29))
    poly("181238", (15, 4), (16, 4), (24, 10), (26, 19), (22, 23),
         (16, 27), (15, 27), (9, 23), (5, 19), (7, 10))
    poly("08132e", (15, 6), (16, 6), (23, 11), (24, 19), (20, 23),
         (15, 25), (8, 21), (7, 15), (9, 10))
    line("fbe5ff", (5, 11), (6, 9), (12, 4))
    line("d092ff", (20, 5), (25, 9))
    line("ba6aff", (27, 15), (28, 19), (26, 21))
    line("8d57fb", (6, 19), (10, 23), (15, 26))
    line("5731b9", (25, 18), (22, 22), (17, 26))

    # Each tongue bends at a different phase. The white-hot soul floats inside.
    tip = 15 + round(2 * sin(a))
    bend = 16 + round(1.6 * cos(a))
    top = 7 + round(sin(2 * a))
    left = 12 + round(2 * cos(2 * a + 1))
    right = 12 + round(2 * sin(2 * a))
    y = 18 + round(0.7 * sin(a))
    poly("073663", (9, 16), (15, 10), (22, 15), (23, 20), (19, 24), (14, 24), (9, 21))
    poly("0b93b8", (9, left), (12, 16), (bend-2, 11), (tip, top),
         (bend+2, 11), (19, 15), (22, right), (22, 19), (19, 23),
         (15, 24), (10, 21), (9, 18))
    poly("0de2db", (10, left+2), (13, 17), (bend-1, 11), (tip, top),
         (bend+1, 11), (18, 16), (21, right+2), (21, 19),
         (18, 22), (14, 23), (11, 20))
    poly("62fff2", (11, 17), (14, 18), (15, 14), (bend, 11),
         (18, 17), (20, 16), (19, 20), (16, 22), (13, 21))
    poly("ecffff", (12, y), (15, y-3), (16, y-5), (19, y), (18, y+2),
         (16, y+3), (15, y+3), (13, y+2))
    for x in (14, 17):
        line("075073", (x, y), (x, y+1))

    # Rising embers and a traveling glint across the cut edges.
    for i, x in enumerate((8, 12, 19, 23)):
        age = (t + i * 5) % 16
        if age < 12:
            h = (16 if i in (0, 3) else 12) - age // 2
            line(("128ea9", "66fffc", "e0ffff", "1085aa")[age // 3], (x, h), (x, h))
    for x, h, phase in ((7, 8, 0), (24, 22, 8)):
        step = (phase + t) % 16
        if step < 5:
            r = 2 - abs(step - 2)
            line("ffdeff", (x-r, h), (x+r, h))
            line("ffffff", (x, h-r), (x, h+r))
    return image


if __name__ == "__main__":
    texture = Path("src/main/resources/assets/caveborn/textures/item/soul_core.png")
    sheet = Image.new("RGBA", (32, 32 * 16))
    preview = []
    for t in range(16):
        frame = crystal(t)
        sheet.paste(frame, (0, t * 32))
        tile = Image.new("RGB", (40, 40), "#171426")
        tile.paste(frame, (4, 4), frame)
        preview.append(tile.resize((280, 280), Image.Resampling.NEAREST))
    sheet.save(texture)
    texture.with_suffix(".png.mcmeta").write_text('{"animation": {"frametime": 2}}\n', encoding="utf-8")
    Path("build").mkdir(exist_ok=True)
    preview[0].save("build/soul-core.gif", save_all=True, append_images=preview[1:], duration=100, loop=0)
