"""Writes the dock's geometry: python tools/scripts/dock_geometry.py assets/geometry

A dock is put together from planks, logs and a thatched roof, with the regions of the tribes' own building textures that
show those. Its pier leads along the x axis, which the game turns towards the sea.
"""
import math
import pathlib
import sys

HEADER = """<?xml version="1.0" encoding="ISO-8859-1" standalone="yes"?>
<!DOCTYPE mesh [
    <!ELEMENT mesh       (polygons)>
    <!ELEMENT polygons   (polygon+)>
    <!ELEMENT polygon    (vertex+)>
    <!ELEMENT vertex     (skin+)>
    <!ELEMENT skin        EMPTY>
    <!ATTLIST mesh texture CDATA #REQUIRED>
    <!ATTLIST vertex x CDATA #REQUIRED>
    <!ATTLIST vertex y CDATA #REQUIRED>
    <!ATTLIST vertex z CDATA #REQUIRED>
    <!ATTLIST vertex r CDATA #REQUIRED>
    <!ATTLIST vertex g CDATA #REQUIRED>
    <!ATTLIST vertex b CDATA #REQUIRED>
    <!ATTLIST vertex a CDATA #REQUIRED>
    <!ATTLIST vertex nx CDATA #REQUIRED>
    <!ATTLIST vertex ny CDATA #REQUIRED>
    <!ATTLIST vertex nz CDATA #REQUIRED>
    <!ATTLIST vertex u CDATA #REQUIRED>
    <!ATTLIST vertex v CDATA #REQUIRED>
    <!ATTLIST skin bone CDATA #REQUIRED>
    <!ATTLIST skin weight CDATA #REQUIRED>
]>
"""

# Regions of the building textures as (left, top, right, bottom), and whether the grain runs from left to right
STYLES = {
    "vikings": dict(texture="viking_buildings_hi", plank=(.670, .538, .962, .982), rows=12, along_u=True,
                    log=(.010, .690, .550, .765), thatch=(.040, .250, .240, .470)),
    "natives": dict(texture="native_building_hi", plank=(.660, .220, .750, .330), rows=7, along_u=False,
                    log=(.014, .787, .160, .848), thatch=(.020, .285, .235, .432)),
}


def sub(a, b): return tuple(x - y for x, y in zip(a, b))
def add(a, b, s=1.): return tuple(x + y * s for x, y in zip(a, b))
def cross(a, b): return a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]


def unit(a):
    length = math.sqrt(sum(x * x for x in a)) or 1.
    return tuple(x / length for x in a)


class Mesh:
    def __init__(self, style):
        self.style = STYLES[style]
        self.polygons = []
        self.count = 0

    def face(self, points, uvs, normals=None):
        flat = unit(cross(sub(points[1], points[0]), sub(points[2], points[0])))
        for i in range(1, len(points) - 1):
            self.polygons.append([(points[k], normals[k] if normals else flat, uvs[k]) for k in (0, i, i + 1)])

    def beam(self, start, end, width, height, up=(0., 0., 1.)):
        """A plank or a beam from one point to another. Each one shows another row of the texture's planks."""
        forward = unit(sub(end, start))
        side = unit(cross(up, forward))
        top = cross(forward, side)
        left, upper, right, lower = self.style["plank"]
        row = self.count * 5 % self.style["rows"]
        self.count += 1
        along_u = self.style["along_u"]
        size = ((lower - upper) if along_u else (right - left)) / self.style["rows"]
        low = (upper if along_u else left) + row * size + size * .06
        high = low + size * .88
        a, b = (left, right) if along_u else (upper, lower)
        corner = lambda p, s, t: add(add(p, side, s * width / 2), top, t * height / 2)
        uv = lambda along, across: (along, across) if along_u else (across, along)
        for s, t, s2, t2 in ((1, 1, -1, 1), (-1, -1, 1, -1), (-1, 1, -1, -1), (1, -1, 1, 1)):
            points = [corner(start, s, t), corner(start, s2, t2), corner(end, s2, t2), corner(end, s, t)]
            self.face(points, [uv(a, low), uv(a, high), uv(b, high), uv(b, low)])
        for p, sign in ((start, -1), (end, 1)):
            points = [corner(p, sign, -1), corner(p, sign, 1), corner(p, -sign, 1), corner(p, -sign, -1)]
            near = a + (b - a) * .04
            self.face(points, [uv(a, low), uv(a, high), uv(near, high), uv(near, low)])

    def log(self, start, end, radius, sides=7, taper=1.):
        forward = unit(sub(end, start))
        side = unit(cross((0., 1., 0.) if abs(forward[1]) < .9 else (1., 0., 0.), forward))
        top = cross(forward, side)
        left, upper, right, lower = self.style["log"]
        length = min(1., math.dist(start, end) / 8.)
        ring = []
        for i in range(sides + 1):
            angle = 2 * math.pi * i / sides
            normal = add(tuple(x * math.cos(angle) for x in side), top, math.sin(angle))
            ring.append((normal, upper + (lower - upper) * i / sides))
        far = left + (right - left) * length
        for (n1, v1), (n2, v2) in zip(ring, ring[1:]):
            points = [add(start, n1, radius), add(start, n2, radius), add(end, n2, radius * taper),
                      add(end, n1, radius * taper)]
            self.face(points, [(left, v1), (left, v2), (far, v2), (far, v1)], [n1, n2, n2, n1])
        cap = [add(end, n, radius * taper) for n, _ in ring[:-1]]
        self.face(cap, [(left + .01 * (i % 2), v) for i, (_, v) in enumerate(ring[:-1])])

    def box(self, center, half):
        x, y, z = center
        self.beam((x - half[0], y, z), (x + half[0], y, z), 2 * half[1], 2 * half[2])

    def roof(self, low_a, low_b, high_b, high_a):
        """One side of a thatched roof, with its fringe along the lower edge. Seen from below as well."""
        left, upper, right, lower = self.style["thatch"]
        points = [low_a, low_b, high_b, high_a]
        uvs = [(left, lower), (right, lower), (right, upper), (left, upper)]
        self.face(points, uvs)
        self.face([add(p, (0., 0., -.1)) for p in points[::-1]], uvs[::-1])

    def write(self, path):
        lines = [HEADER, f'<mesh texture="{self.style["texture"]}">\n    <polygons>\n']
        for polygon in self.polygons:
            lines.append("        <polygon>\n")
            for (x, y, z), (nx, ny, nz), (u, v) in polygon:
                lines.append(f'            <vertex x="{x * SCALE:.4f}" y="{y * SCALE:.4f}" z="{z * SCALE:.4f}" r="1" g="1" b="1" a="1" '
                             f'nx="{nx:.4f}" ny="{ny:.4f}" nz="{nz:.4f}" u="{u:.5f}" v="{1 - v:.5f}">'
                             '<skin bone="dummy_bone" weight="1"/></vertex>\n')
            lines.append("        </polygon>\n")
        lines.append("    </polygons>\n</mesh>\n")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text("".join(lines))
        print(path, len(self.polygons), "triangles")


DECK = .75
PIER_END = 13.2
SCALE = .86  # keeps the corners off the stones that may lie beside a building's round footprint


def piles(mesh, spread):
    for x in (-3.3, 0., 3.2):
        for y in (-3.1, 3.1):
            mesh.log((x, y, -1.5), (x, y, DECK + .55), .24 * spread, taper=.92)
    for x in (6.6, 9.6, 12.7):
        for y in (-1.25, 1.25):
            mesh.log((x, y, -7.), (x, y, DECK + .65), .21 * spread, taper=.9)


def deck(mesh, share=1.):
    for y in (-2.6, 0., 2.6):
        mesh.beam((-3.6, y, DECK - .22), (3.6, y, DECK - .22), .28, .24)
    planks = 13
    for i in range(int(planks * share)):
        x = -3.45 + i * .545
        out = (i * 7 % 3) * .09
        mesh.beam((x, -3.3 - out, DECK - (i % 3) * .012), (x, 3.3 + out, DECK), .5, .1)
    for y in (-.8, .8):
        mesh.beam((3.3, y, DECK - .2), (PIER_END, y, DECK - .2), .22, .2)
    planks = 19
    for i in range(int(planks * share)):
        x = 3.73 + i * .51
        out = (i * 5 % 4) * .07
        mesh.beam((x, -1.2 - out, DECK - (i % 2) * .015), (x, 1.2 + out, DECK), .46, .1)


def hut(mesh, vikings, roofed):
    back, front, side, wall = -3.3, -.7, 2.5, 2.75
    for x in (back, front):
        for y in (-side, side):
            mesh.log((x, y, DECK), (x, y, wall), .17)
        mesh.log((x, 0., DECK), (x, 0., wall + 1.55), .15)
        mesh.log((x, -side - .3, wall), (x, side + .3, wall), .13)
    for y in (-side, side):
        mesh.log((back - .4, y, wall), (front + .4, y, wall), .14)
    if not roofed:
        return
    boards = 5
    for i in range(boards):
        z = DECK + .25 + i * .4
        mesh.beam((back, -side, z), (back, side, z), .37, .1, up=(1., 0., 0.))
        for y in (-side, side):
            mesh.beam((back, y, z), (front, y, z), .37, .1, up=(0., 1., 0.))
    ridge = wall + (1.75 if vikings else 2.05)
    over, eave = .75, wall - .35
    for sign in (-1, 1):
        a, b = (front + over, sign * (side + .75), eave), (back - over, sign * (side + .75), eave)
        c, d = (back - over, 0., ridge), (front + over, 0., ridge)
        mesh.roof(*((a, b, c, d) if sign > 0 else (b, a, d, c)))
    mesh.log((back - over - .15, 0., ridge), (front + over + .15, 0., ridge), .13)
    if vikings:  # crossed boards at the gables, as on the other houses
        for x in (back - over, front + over):
            for sign in (-1, 1):
                mesh.beam((x, sign * (side + .8), eave - .1), (x, -sign * .55, ridge + .5), .26, .1, up=(1., 0., 0.))


def crane(mesh):
    foot, top = (2.6, -2.3, DECK), (2.6, -2.3, 5.3)
    mesh.log(foot, top, .2, taper=.8)
    tip = (7.4, -2.9, 5.7)
    mesh.log((1.6, -2.15, 4.7), tip, .14, taper=.7)
    mesh.log((2.6, -2.3, 3.), (5.1, -2.6, 5.15), .1)
    mesh.log(tip, (7.4, -2.9, 2.6), .04, sides=4)
    mesh.box((7.4, -2.9, 2.3), (.5, .4, .32))


def goods(mesh):
    for center, half in (((.4, 2.3, 1.2), (.5, .45, .4)), ((1.5, 2.45, 1.1), (.42, .38, .3)), ((.6, 2.35, 1.85),
                                                                                             (.35, .32, .26))):
        mesh.box(center, half)
    for x, y in ((2.3, 2.4), (2.8, 1.65)):
        mesh.log((x, y, DECK), (x, y, DECK + .95), .36, sides=9, taper=.95)


def main(root):
    for tribe in STYLES:
        vikings = tribe == "vikings"
        spread = 1. if vikings else .8
        start = Mesh(tribe)
        piles(start, spread)
        deck(start, .35)
        half = Mesh(tribe)
        piles(half, spread)
        deck(half)
        hut(half, vikings, False)
        built = Mesh(tribe)
        piles(built, spread)
        deck(built)
        hut(built, vikings, True)
        crane(built)
        goods(built)
        for name, mesh in ("dock_start", start), ("dock_build", half), ("dock_built", built):
            mesh.write(pathlib.Path(root) / tribe / "dock" / f"{name}.xml")


if __name__ == "__main__":
    main(sys.argv[1])
