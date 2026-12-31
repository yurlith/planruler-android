"""Regenerates the 1:50 test plans in ../resources/plans (needs reportlab).

Both files show the same drawing with the title block "1:50, A1". The first keeps the A1
sheet; the second is that sheet shrunk to A3, as "fit to page" does, so its real scale is
about 1:100. Known dimensions in real metres, from the lower left corner of the building:
horizontal 5.000 m, vertical 4.000 m, diagonal 5.000 m (3-4-5).
"""
from pathlib import Path
from reportlab.pdfgen import canvas

MM = 72 / 25.4
A1 = (841.0, 594.0)
A3 = (420.0, 297.0)
ORIGIN = (120.0, 100.0)  # paper mm of the building corner on A1
OUT = Path(__file__).resolve().parent.parent / "resources" / "plans"


def draw(c):
    """The A1 sheet, in paper millimetres."""
    def p(x, y):  # real metres to paper mm at 1:50
        return ORIGIN[0] + x * 20, ORIGIN[1] + y * 20

    def line(x1, y1, x2, y2, width):
        c.setLineWidth(width)
        c.line(*p(x1, y1), *p(x2, y2))

    def dim(x1, y1, x2, y2, label, dx=0.0, dy=0.0):
        line(x1, y1, x2, y2, 0.18)
        for x, y in ((x1, y1), (x2, y2)):
            line(x - .12, y - .12, x + .12, y + .12, 0.35)
        c.setFont("Helvetica", 5)
        c.drawCentredString(*p((x1 + x2) / 2 + dx, (y1 + y2) / 2 + dy), label)

    c.setLineWidth(0.7)
    c.rect(20, 10, A1[0] - 30, A1[1] - 20)
    c.setLineWidth(0.8)
    c.rect(*p(0, 0), 28 * 20, 20 * 20)
    c.rect(*p(-.24, -.24), 28.48 * 20, 20.48 * 20)
    for x in (5, 10, 15, 20, 25):
        line(x, 0, x, 8, 0.5)
        line(x, 12, x, 20, 0.5)
    for y in (8, 12):
        line(0, y, 28, y, 0.5)
    dim(5, 4, 10, 4, "5000", dy=.12)
    dim(12, 2, 12, 6, "4000", dx=-.4)
    dim(16, 2, 19, 6, "5000", dx=-.5)
    dim(0, -1.2, 28, -1.2, "28000", dy=.12)
    c.setLineWidth(0.5)
    c.rect(A1[0] - 190, 10, 180, 55)
    c.setFont("Helvetica", 12)
    c.drawString(A1[0] - 182, 44, "PlanRuler test plan")
    c.drawString(A1[0] - 182, 24, "Scale 1:50   Sheet A1")


def write(name, sheet):
    c = canvas.Canvas(str(OUT / name), pagesize=(sheet[0] * MM, sheet[1] * MM), invariant=1)
    c.scale(MM, MM)
    k = min(sheet[0] / A1[0], sheet[1] / A1[1])
    c.translate((sheet[0] - A1[0] * k) / 2, (sheet[1] - A1[1] * k) / 2)
    c.scale(k, k)
    draw(c)
    c.showPage()
    c.save()


OUT.mkdir(parents=True, exist_ok=True)
write("plan-1-50-a1.pdf", A1)
write("plan-1-50-a1-shrunk-to-a3.pdf", A3)
