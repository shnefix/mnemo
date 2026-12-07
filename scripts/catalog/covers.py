"""Draws the cover image of each catalog deck: catalog/covers/<id>.png (any picture works too)."""
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
FONT = ROOT / "composeApp/src/commonMain/composeResources/font/bricolage_800.ttf"
COVERS = {  # id: (label, top colour, bottom colour)
    "english": ("EN", "#ff7a59", "#c2410c"),
    "english-b2": ("B2", "#f59e0b", "#b45309"),
    "german-a0": ("A0", "#facc15", "#a16207"),
    "german-a1": ("A1", "#22c55e", "#15803d"),
    "ai": ("AI", "#6366f1", "#3730a3"),
    "ai-engineering": ("AIE", "#0ea5e9", "#0f4c81"),
    "polite-english": ("Hi", "#ec4899", "#9d174d"),
    "hands-on-llm": ("LLM", "#14b8a6", "#0f766e"),
    "rag-cookbook": ("RAG", "#8b5cf6", "#5b21b6"),
    "vector-databases": ("VDB", "#06b6d4", "#155e75"),
    "hands-on-ml": ("ML", "#ef4444", "#991b1b"),
    "storytelling-data": ("SWD", "#84cc16", "#3f6212"),
}
S = 256

def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))

for cid, (label, top, bottom) in COVERS.items():
    a, b = rgb(top), rgb(bottom)
    img = Image.new("RGB", (S, S))
    d = ImageDraw.Draw(img)
    for y in range(S):
        t = y / (S - 1)
        d.line([(0, y), (S, y)], fill=tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3)))
    d.ellipse((S * 0.55, -S * 0.2, S * 1.3, S * 0.55), fill=tuple(min(255, c + 30) for c in a))
    font = ImageFont.truetype(str(FONT), 110 if len(label) < 3 else 84)
    d.text((S / 2, S / 2 + 8), label, font=font, fill="white", anchor="mm")
    img.save(ROOT / "catalog/covers" / f"{cid}.png", optimize=True)
    print("wrote", cid)
