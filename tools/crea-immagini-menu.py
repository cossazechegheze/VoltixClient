# ============================================================================
#  crea-immagini-menu.py - prepara le immagini del menu principale della mod.
#
#  Cosa fa:
#   - copia i due sfondi (16:9 e quello piu' alto) dentro la mod
#   - crea l'"alone" azzurro che sta dietro al logo
#   - disegna le icone bianche dei pulsanti (persona, persone, link, freccia, X)
#
#  Le icone sono disegnate 4 volte piu' grandi e poi rimpicciolite:
#  cosi' i bordi vengono morbidi (anti-aliasing).
#
#  Uso:  python tools/crea-immagini-menu.py   (serve Pillow: pip install pillow)
# ============================================================================
import os
import shutil
from PIL import Image, ImageDraw, ImageFilter

QUI = os.path.dirname(os.path.abspath(__file__))
PROGETTO = os.path.dirname(QUI)
GRAFICA = os.path.join(os.path.dirname(PROGETTO), "VoltixClient-grafica")
LOGO = os.path.join(PROGETTO, "app", "icona", "voltixclient-logo-512.png")
USCITA = os.path.join(PROGETTO, "src", "main", "resources", "assets", "voltixclient", "textures", "menu")

AZZURRO = (56, 189, 248)


def sfondi():
    # Gli sfondi li copiamo identici: mai peggiorare la qualita'.
    shutil.copyfile(os.path.join(GRAFICA, "voltix-menu-background-1920x1080.png"), os.path.join(USCITA, "sfondo_16x9.png"))
    shutil.copyfile(os.path.join(GRAFICA, "voltix-menu-background-originale.png"), os.path.join(USCITA, "sfondo_alto.png"))


def alone():
    # Prendiamo la forma del logo (la trasparenza), la allarghiamo e la sfochiamo.
    logo = Image.open(LOGO).convert("RGBA")
    tela = Image.new("L", (768, 768), 0)
    tela.paste(logo.getchannel("A"), (128, 128))
    tela = tela.filter(ImageFilter.MaxFilter(15)).filter(ImageFilter.GaussianBlur(48))
    colore = Image.new("RGBA", tela.size, AZZURRO + (0,))
    colore.putalpha(tela.point(lambda a: int(a * 0.85)))
    colore.save(os.path.join(USCITA, "alone_logo.png"))


def logo_menu():
    # Nel riferimento il logo ha l'interno dell'esagono scuro: lo riempiamo noi.
    # Troviamo l'"interno" cosi': tutto quello che NON si raggiunge dal bordo
    # dell'immagine senza attraversare il disegno del logo.
    logo = Image.open(LOGO).convert("RGBA")
    l, a = logo.size
    pieno = logo.getchannel("A").point(lambda v: 255 if v > 40 else 0)
    fuori = Image.new("L", (l + 2, a + 2), 0)
    fuori.paste(pieno, (1, 1))
    ImageDraw.floodfill(fuori, (0, 0), 128)
    interno = fuori.crop((1, 1, l + 1, a + 1)).point(lambda v: 255 if v == 0 else 0)
    interno = interno.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(1))
    fondo = Image.new("RGBA", logo.size, (6, 10, 20, 0))
    fondo.putalpha(interno)
    Image.alpha_composite(fondo, logo).save(os.path.join(USCITA, "logo_menu.png"))


def icona(nome, disegna):
    grande = Image.new("RGBA", (384, 384), (255, 255, 255, 0))
    d = ImageDraw.Draw(grande)
    disegna(d)
    grande.resize((96, 96), Image.LANCZOS).save(os.path.join(USCITA, nome + ".png"))


B = (255, 255, 255, 255)


def persona(d, cx=192, s=1.0):
    # testa (cerchio) + busto (mezza ellisse)
    d.ellipse((cx - 62 * s, 50, cx + 62 * s, 174), fill=B)
    d.pieslice((cx - 118 * s, 200, cx + 118 * s, 430), 180, 360, fill=B)


def persone(d):
    # due persone: una dietro (a destra, piu' piccola) e una davanti
    d.ellipse((222, 70, 318, 166), fill=B)
    d.pieslice((180, 196, 360, 380), 180, 360, fill=B)
    # spazio trasparente attorno alla persona davanti, per staccarla
    d.ellipse((58, 34, 210, 186), fill=(255, 255, 255, 0))
    d.pieslice((10, 182, 258, 452), 180, 360, fill=(255, 255, 255, 0))
    d.ellipse((74, 50, 194, 170), fill=B)
    d.pieslice((26, 198, 242, 436), 180, 360, fill=B)


def link(d):
    # due anelli arrotondati in diagonale (catena)
    for (x, y) in ((70, 170), (170, 70)):
        tmp = Image.new("L", (384, 384), 0)
        t = ImageDraw.Draw(tmp)
        t.rounded_rectangle((0, 0, 210, 110), radius=55, outline=255, width=30)
        tmp = tmp.crop((0, 0, 212, 112)).rotate(45, expand=True, resample=Image.BICUBIC)
        d._image.paste((255, 255, 255, 255), (x - 20, y - 20), tmp)


def freccia_giu(d):
    d.polygon([(96, 140), (288, 140), (192, 260)], fill=B)


def chiudi(d):
    d.line((100, 100, 284, 284), fill=B, width=36)
    d.line((284, 100, 100, 284), fill=B, width=36)
    for (x, y) in ((100, 100), (284, 284), (284, 100), (100, 284)):
        d.ellipse((x - 18, y - 18, x + 18, y + 18), fill=B)


if __name__ == "__main__":
    os.makedirs(USCITA, exist_ok=True)
    sfondi()
    logo_menu()
    alone()
    icona("persona", persona)
    icona("persone", persone)
    icona("link", link)
    icona("freccia_giu", freccia_giu)
    icona("chiudi", chiudi)
    print("Immagini del menu create in", USCITA)
