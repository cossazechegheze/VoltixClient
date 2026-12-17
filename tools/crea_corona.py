# Disegna la corona dei developer di VoltixClient (pixel art originale, 16x16, sfondo trasparente).
# Oro con un riflesso azzurro (i colori di Voltix). Uso: python tools/crea_corona.py
# Crea: src/main/resources/assets/voltixclient/textures/corona.png (solo nella mod: la corona
#       si vede SOLO sul nametag in gioco, non nel launcher). L'immagine è ritagliata (15x11).
from pathlib import Path
from PIL import Image

# Ogni lettera è un colore; "." è trasparente.
DISEGNO = [
    "................",
    "................",
    "..A.....C.....A.",
    ".AYA...CBC...AYA",
    "..O.....C.....O.",
    "..OY...YOY...YO.",
    "..OOY.YOOOY.YOO.",
    "..OOOYOOOOOYOOO.",
    "..OOOOOOOOOOOOO.",
    "..SBSSSCSSSBSSS.",
    "..SCSSBBBSSCSSS.",
    "..SSSSSCSSSSSSS.",
    "..DDDDDDDDDDDDD.",
    "................",
    "................",
    "................",
]

COLORI = {
    "Y": (255, 224, 102, 255),  # oro chiaro (luce)
    "O": (245, 179, 30, 255),   # oro
    "S": (214, 140, 18, 255),   # oro scuro (fascia)
    "D": (150, 92, 10, 255),    # bordo in basso (ombra)
    "A": (255, 236, 150, 255),  # punte
    "C": (56, 189, 248, 255),   # azzurro Voltix (gemme)
    "B": (186, 232, 255, 255),  # riflesso azzurro chiaro
}


def disegna() -> Image.Image:
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, riga in enumerate(DISEGNO):
        assert len(riga) == 16, f"riga {y} lunga {len(riga)}"
        for x, c in enumerate(riga):
            if c != ".":
                img.putpixel((x, y), COLORI[c])
    return img.crop(img.getbbox())  # via i bordi vuoti: così è alta come il testo


if __name__ == "__main__":
    radice = Path(__file__).resolve().parent.parent
    img = disegna()
    percorso = radice / "src/main/resources/assets/voltixclient/textures/corona.png"
    img.save(percorso)
    print("creata", percorso.relative_to(radice), img.size)
