"""Make TrueType (glyf) fonts Minecraft can load: static Inter weights from the variable font, Playfair CFF -> TTF."""
import sys
from fontTools.ttLib import TTFont, newTable
from fontTools.varLib import instancer
from fontTools.pens.cu2quPen import Cu2QuPen
from fontTools.pens.ttGlyphPen import TTGlyphPen

inter_var, playfair_otf, out = sys.argv[1], sys.argv[2], sys.argv[3]

for weight, name in [(400, "regular"), (500, "medium"), (600, "semibold"), (700, "bold")]:
    f = TTFont(inter_var)
    axes = {a.axisTag: a for a in f["fvar"].axes}
    loc = {"wght": weight}
    if "slnt" in axes:
        loc["slnt"] = 0
    if "opsz" in axes:
        loc["opsz"] = max(axes["opsz"].minValue, min(axes["opsz"].maxValue, 14))
    st = instancer.instantiateVariableFont(f, loc, updateFontNames=False)
    st.save(f"{out}/inter_{name}.ttf")
    print("inter", name, "glyphs", len(st.getGlyphOrder()))


from fontTools.pens.transformPen import TransformPen


def otf_to_ttf(src, dst, slant=0.0):
    f = TTFont(src)
    glyph_order = f.getGlyphOrder()
    glyph_set = f.getGlyphSet()
    glyf = newTable("glyf")
    glyf.glyphOrder = glyph_order
    glyf.glyphs = {}
    for g in glyph_order:
        pen = TTGlyphPen(glyph_set)
        target = Cu2QuPen(pen, 1.0, reverse_direction=True)
        if slant:
            # synthetic italic baked into the outlines: x += slant * y (font units, y up)
            target = TransformPen(target, (1, 0, slant, 1, 0, 0))
        glyph_set[g].draw(target)
        glyf.glyphs[g] = pen.glyph()
    f["glyf"] = glyf
    f["loca"] = newTable("loca")
    maxp = f["maxp"]
    maxp.tableVersion = 0x00010000
    for attr in ("maxZones", "maxTwilightPoints", "maxStorage", "maxFunctionDefs", "maxInstructionDefs",
                 "maxStackElements", "maxSizeOfInstructions", "maxComponentElements"):
        setattr(maxp, attr, 0)
    maxp.maxZones = 1
    maxp.maxComponentDepth = 0
    f["head"].glyphDataFormat = 0
    f["post"].formatType = 2.0
    f["post"].extraNames = []
    f["post"].mapping = {}
    del f["CFF "]
    if "VORG" in f:
        del f["VORG"]
    f.sfntVersion = "\x00\x01\x00\x00"
    f.save(dst)
    print("playfair glyphs", len(glyph_order))


from fontTools.pens.recordingPen import RecordingPen


def lerp_ops(a, b, t):
    """Blend two recorded outlines with the same structure; None if they differ."""
    if len(a) != len(b):
        return None
    out = []
    for (op1, pts1), (op2, pts2) in zip(a, b):
        if op1 != op2 or len(pts1) != len(pts2):
            return None
        out.append((op1, tuple((p1[0] + (p2[0] - p1[0]) * t, p1[1] + (p2[1] - p1[1]) * t) for p1, p2 in zip(pts1, pts2))))
    return out


def blended_playfair(regular, black, dst, t, slant):
    """Playfair at a weight between Regular (400) and Black (900): t=0.4 ~ 600. Slanted, TrueType outlines."""
    f = TTFont(regular)
    fb = TTFont(black)
    gs = f.getGlyphSet()
    gsb = fb.getGlyphSet()
    order = f.getGlyphOrder()
    glyf = newTable("glyf")
    glyf.glyphOrder = order
    glyf.glyphs = {}
    blended = 0
    hmtx = f["hmtx"].metrics
    hmtx_b = fb["hmtx"].metrics
    for g in order:
        ra = RecordingPen()
        gs[g].draw(ra)
        ops = ra.value
        if g in gsb:
            rb = RecordingPen()
            gsb[g].draw(rb)
            mixed = lerp_ops(ra.value, rb.value, t)
            if mixed is not None:
                ops = mixed
                blended += 1
                if g in hmtx_b:
                    w1, l1 = hmtx[g]
                    w2, _ = hmtx_b[g]
                    hmtx[g] = (round(w1 + (w2 - w1) * t), l1)
        pen = TTGlyphPen(None)
        target = Cu2QuPen(pen, 1.0, reverse_direction=True)
        if slant:
            target = TransformPen(target, (1, 0, slant, 1, 0, 0))
        rp = RecordingPen()
        rp.value = ops
        rp.replay(target)
        glyf.glyphs[g] = pen.glyph()
    f["glyf"] = glyf
    f["loca"] = newTable("loca")
    maxp = f["maxp"]
    maxp.tableVersion = 0x00010000
    for attr in ("maxZones", "maxTwilightPoints", "maxStorage", "maxFunctionDefs", "maxInstructionDefs",
                 "maxStackElements", "maxSizeOfInstructions", "maxComponentElements"):
        setattr(maxp, attr, 0)
    maxp.maxZones = 1
    maxp.maxComponentDepth = 0
    f["head"].glyphDataFormat = 0
    f["post"].formatType = 2.0
    f["post"].extraNames = []
    f["post"].mapping = {}
    del f["CFF "]
    if "VORG" in f:
        del f["VORG"]
    f.sfntVersion = "\x00\x01\x00\x00"
    f.save(dst)
    print("playfair blended", blended, "of", len(order))


if len(sys.argv) > 4:
    blended_playfair(playfair_otf, sys.argv[4], f"{out}/playfair_italic.ttf", 0.4, 0.2)
else:
    otf_to_ttf(playfair_otf, f"{out}/playfair_italic.ttf", slant=0.2)
