package com.voltixclient.gui.componenti;

import com.voltixclient.core.render.RenderBackend;

/**
 * Icone disegnate con semplici linee e forme (niente immagini).
 * Ogni icona sta in un quadrato di lato 'd' con centro (cx, cy).
 * Per aggiungere un'icona: aggiungi un "case" con il suo disegno.
 */
public final class Icone {
	private Icone() {
	}

	public static void disegna(RenderBackend r, String nome, double cx, double cy, double d, int c) {
		double s = d / 16.0;          // un "pixel" dell'icona
		double sp = Math.max(1, 1.5 * s); // spessore delle linee
		double x = cx - d / 2;
		double y = cy - d / 2;
		switch (nome) {
			case "fps": // un monitor
				r.bordoArrotondato(x + 1 * s, y + 2 * s, 14 * s, 10 * s, 2 * s, sp, c);
				r.rettangolo(cx - 0.75 * s, y + 12 * s, 1.5 * s, 2 * s, c);
				r.rettangolo(cx - 4 * s, y + 14 * s, 8 * s, sp, c);
				r.linea(x + 4 * s, y + 9 * s, x + 7 * s, y + 6 * s, sp, c);
				r.linea(x + 7 * s, y + 6 * s, x + 9 * s, y + 8 * s, sp, c);
				r.linea(x + 9 * s, y + 8 * s, x + 12 * s, y + 5 * s, sp, c);
				break;
			case "cps": // un mouse
				r.bordoArrotondato(x + 4 * s, y + 1 * s, 8 * s, 14 * s, 4 * s, sp, c);
				r.rettangolo(cx - sp / 2, y + 1 * s, sp, 5 * s, c);
				r.rettangolo(x + 4 * s, y + 6 * s, 8 * s, sp, c);
				break;
			case "ping": // barre del segnale
				for (int i = 0; i < 4; i++) {
					double h = (i + 1) * 3 * s;
					r.rettangoloArrotondato(x + (1 + i * 4) * s, y + 15 * s - h, 2.5 * s, h, s, c);
				}
				break;
			case "keystrokes": // tasti W A S D
				r.bordoArrotondato(x + 5.5 * s, y + 2 * s, 5 * s, 5 * s, s, sp, c);
				for (int i = 0; i < 3; i++) {
					r.bordoArrotondato(x + (0.5 + i * 5) * s, y + 8 * s, 5 * s, 5 * s, s, sp, c);
				}
				break;
			case "armatura": // una corazza
				r.linea(x + 3 * s, y + 3 * s, x + 6 * s, y + 2 * s, sp, c);
				r.linea(x + 13 * s, y + 3 * s, x + 10 * s, y + 2 * s, sp, c);
				r.linea(x + 6 * s, y + 2 * s, cx, y + 5 * s, sp, c);
				r.linea(x + 10 * s, y + 2 * s, cx, y + 5 * s, sp, c);
				r.linea(x + 3 * s, y + 3 * s, x + 4 * s, y + 14 * s, sp, c);
				r.linea(x + 13 * s, y + 3 * s, x + 12 * s, y + 14 * s, sp, c);
				r.linea(x + 4 * s, y + 14 * s, x + 12 * s, y + 14 * s, sp, c);
				break;
			case "watermark": // un fulmine (come il logo)
				r.linea(x + 10 * s, y + 1 * s, x + 5 * s, y + 9 * s, sp, c);
				r.linea(x + 5 * s, y + 9 * s, x + 10 * s, y + 8 * s, sp, c);
				r.linea(x + 10 * s, y + 8 * s, x + 6 * s, y + 15 * s, sp, c);
				break;
			case "orologio":
				r.bordoArrotondato(x + 1 * s, y + 1 * s, 14 * s, 14 * s, 7 * s, sp, c);
				r.linea(cx, cy, cx, y + 4 * s, sp, c);
				r.linea(cx, cy, x + 11 * s, cy + 2 * s, sp, c);
				break;
			case "coordinate": // una bussola
				r.bordoArrotondato(x + 1 * s, y + 1 * s, 14 * s, 14 * s, 7 * s, sp, c);
				r.linea(cx, y + 3 * s, cx + 2 * s, cy, sp, c);
				r.linea(cx + 2 * s, cy, cx, y + 13 * s, sp, c);
				r.linea(cx, y + 13 * s, cx - 2 * s, cy, sp, c);
				r.linea(cx - 2 * s, cy, cx, y + 3 * s, sp, c);
				break;
			case "pozioni": // una boccetta
				r.rettangolo(x + 6 * s, y + 1 * s, 4 * s, sp, c);
				r.rettangolo(x + 6.5 * s, y + 1 * s, sp, 5 * s, c);
				r.rettangolo(x + 9.5 * s - sp, y + 1 * s, sp, 5 * s, c);
				r.bordoArrotondato(x + 3 * s, y + 6 * s, 10 * s, 9 * s, 4 * s, sp, c);
				r.rettangoloArrotondato(x + 5 * s, y + 10 * s, 6 * s, 3 * s, s, c);
				break;
			case "zoom": // una lente
				r.bordoArrotondato(x + 1 * s, y + 1 * s, 10 * s, 10 * s, 5 * s, sp, c);
				r.linea(x + 9.5 * s, y + 9.5 * s, x + 15 * s, y + 15 * s, sp * 1.4, c);
				break;
			case "mirino":
				r.rettangolo(cx - sp / 2, y + 1 * s, sp, 5 * s, c);
				r.rettangolo(cx - sp / 2, y + 10 * s, sp, 5 * s, c);
				r.rettangolo(x + 1 * s, cy - sp / 2, 5 * s, sp, c);
				r.rettangolo(x + 10 * s, cy - sp / 2, 5 * s, sp, c);
				r.cerchio(cx, cy, sp * 0.8, c);
				break;
			case "blocco": // un cubo visto di sbieco
				r.linea(cx, y + 1 * s, x + 14 * s, y + 4.5 * s, sp, c);
				r.linea(x + 14 * s, y + 4.5 * s, cx, y + 8 * s, sp, c);
				r.linea(cx, y + 8 * s, x + 2 * s, y + 4.5 * s, sp, c);
				r.linea(x + 2 * s, y + 4.5 * s, cx, y + 1 * s, sp, c);
				r.linea(x + 2 * s, y + 4.5 * s, x + 2 * s, y + 11.5 * s, sp, c);
				r.linea(x + 14 * s, y + 4.5 * s, x + 14 * s, y + 11.5 * s, sp, c);
				r.linea(cx, y + 8 * s, cx, y + 15 * s, sp, c);
				r.linea(x + 2 * s, y + 11.5 * s, cx, y + 15 * s, sp, c);
				r.linea(x + 14 * s, y + 11.5 * s, cx, y + 15 * s, sp, c);
				break;
			case "fullbright": // un sole
				r.cerchio(cx, cy, 3.5 * s, c);
				for (int i = 0; i < 8; i++) {
					double ang = Math.PI * i / 4;
					r.linea(cx + Math.cos(ang) * 5.5 * s, cy + Math.sin(ang) * 5.5 * s,
						cx + Math.cos(ang) * 7.5 * s, cy + Math.sin(ang) * 7.5 * s, sp, c);
				}
				break;
			// ---- icone della barra laterale ----
			case "mod": // una griglia
				for (int i = 0; i < 4; i++) {
					r.rettangoloArrotondato(x + (1 + i % 2 * 8) * s, y + (1 + i / 2 * 8) * s, 6 * s, 6 * s, 1.5 * s, c);
				}
				break;
			case "profili": // una cartella
				r.bordoArrotondato(x + 1 * s, y + 4 * s, 14 * s, 10 * s, 2 * s, sp, c);
				r.rettangoloArrotondato(x + 1 * s, y + 2 * s, 6 * s, 3 * s, s, c);
				break;
			case "tasti": // una tastiera
				r.bordoArrotondato(x + 0.5 * s, y + 3 * s, 15 * s, 10 * s, 2 * s, sp, c);
				for (int i = 0; i < 4; i++) {
					r.rettangolo(x + (3 + i * 3) * s, y + 6 * s, 1.5 * s, 1.5 * s, c);
				}
				r.rettangolo(x + 4 * s, y + 9.5 * s, 8 * s, 1.5 * s, c);
				break;
			case "generale": // un ingranaggio
				r.bordoArrotondato(x + 3 * s, y + 3 * s, 10 * s, 10 * s, 5 * s, sp, c);
				r.cerchio(cx, cy, 1.8 * s, c);
				for (int i = 0; i < 8; i++) {
					double ang = Math.PI * i / 4;
					r.linea(cx + Math.cos(ang) * 5 * s, cy + Math.sin(ang) * 5 * s,
						cx + Math.cos(ang) * 7.5 * s, cy + Math.sin(ang) * 7.5 * s, sp * 1.3, c);
				}
				break;
			case "menu": // una casetta
				r.linea(x + 1 * s, y + 8 * s, cx, y + 1.5 * s, sp, c);
				r.linea(cx, y + 1.5 * s, x + 15 * s, y + 8 * s, sp, c);
				r.linea(x + 3.5 * s, y + 6.5 * s, x + 3.5 * s, y + 14.5 * s, sp, c);
				r.linea(x + 12.5 * s, y + 6.5 * s, x + 12.5 * s, y + 14.5 * s, sp, c);
				r.linea(x + 3.5 * s, y + 14.5 * s, x + 12.5 * s, y + 14.5 * s, sp, c);
				break;
			case "temi": // una tavolozza
				r.bordoArrotondato(x + 1 * s, y + 1 * s, 14 * s, 14 * s, 7 * s, sp, c);
				r.cerchio(x + 5 * s, y + 6 * s, 1.5 * s, c);
				r.cerchio(x + 9 * s, y + 4.5 * s, 1.5 * s, c);
				r.cerchio(x + 11.5 * s, y + 8.5 * s, 1.5 * s, c);
				break;
			case "preferenze": // tre slider
				for (int i = 0; i < 3; i++) {
					double yy = y + (3 + i * 5) * s;
					r.rettangolo(x + 1 * s, yy - sp / 2, 14 * s, sp, c);
					r.cerchio(x + (4 + i * 4) * s, yy, 2 * s, c);
				}
				break;
			case "hud": // una finestra con elementi
				r.bordoArrotondato(x + 1 * s, y + 2 * s, 14 * s, 12 * s, 2 * s, sp, c);
				r.rettangolo(x + 3 * s, y + 4.5 * s, 4 * s, 2 * s, c);
				r.rettangolo(x + 9 * s, y + 9.5 * s, 4 * s, 2 * s, c);
				break;
			case "cerca": // lente piccola
				r.bordoArrotondato(x + 2 * s, y + 2 * s, 9 * s, 9 * s, 4.5 * s, sp, c);
				r.linea(x + 9.5 * s, y + 9.5 * s, x + 14 * s, y + 14 * s, sp, c);
				break;
			case "cestino": // elimina
				r.linea(x + 2 * s, y + 4 * s, x + 14 * s, y + 4 * s, sp, c);
				r.linea(x + 6 * s, y + 2 * s, x + 10 * s, y + 2 * s, sp, c);
				r.bordoArrotondato(x + 3.5 * s, y + 5 * s, 9 * s, 10 * s, 1.5 * s, sp, c);
				r.linea(x + 6.5 * s, y + 7.5 * s, x + 6.5 * s, y + 12.5 * s, sp, c);
				r.linea(x + 9.5 * s, y + 7.5 * s, x + 9.5 * s, y + 12.5 * s, sp, c);
				break;
			case "x": // chiudi
				r.linea(x + 3 * s, y + 3 * s, x + 13 * s, y + 13 * s, sp, c);
				r.linea(x + 13 * s, y + 3 * s, x + 3 * s, y + 13 * s, sp, c);
				break;
			case "lucchetto": // mod bloccata dal server
				r.bordoArrotondato(x + 4.5 * s, y + 1.5 * s, 7 * s, 9 * s, 3.5 * s, sp, c);
				r.rettangoloArrotondato(x + 2.5 * s, y + 7 * s, 11 * s, 8 * s, 1.5 * s, c);
				break;
			case "occhio": // freelook
				r.bordoArrotondato(x + 1 * s, y + 4 * s, 14 * s, 8 * s, 4 * s, sp, c);
				r.cerchio(cx, cy, 2.2 * s, c);
				break;
			case "colpo": // hit color: un'esplosione a stella
				for (int i = 0; i < 8; i++) {
					double a = i * Math.PI / 4;
					double lunga = i % 2 == 0 ? 7 : 4;
					r.linea(cx, cy, cx + Math.cos(a) * lunga * s, cy + Math.sin(a) * lunga * s, sp, c);
				}
				break;
			case "sfocatura": // motion blur: tre copie sfumate
				for (int i = 0; i < 3; i++) {
					r.bordoArrotondato(x + (1 + i * 3) * s, y + 4 * s, 8 * s, 8 * s, 2 * s, sp, i == 2 ? c : (c & 0x00FFFFFF) | ((0x40 + 0x40 * i) << 24));
				}
				break;
			case "particelle": // scintille
				r.cerchio(x + 4 * s, y + 4 * s, 1.5 * s, c);
				r.cerchio(x + 11 * s, y + 3 * s, 1 * s, c);
				r.cerchio(x + 8 * s, y + 8 * s, 2 * s, c);
				r.cerchio(x + 3 * s, y + 12 * s, 1 * s, c);
				r.cerchio(x + 12 * s, y + 12 * s, 1.5 * s, c);
				break;
			case "fisica": // oggetto che cade e si sdraia
				r.rettangoloArrotondato(x + 3 * s, y + 12 * s, 10 * s, 2.5 * s, s, c);
				r.bordoArrotondato(x + 5 * s, y + 2 * s, 6 * s, 6 * s, 1.5 * s, sp, c);
				r.linea(cx, y + 8.5 * s, cx, y + 10.5 * s, sp, c);
				break;
			case "tnt":
				r.bordoArrotondato(x + 2 * s, y + 5 * s, 12 * s, 10 * s, 1.5 * s, sp, c);
				r.rettangolo(x + 2 * s, y + 9 * s, 12 * s, sp, c);
				r.linea(cx, y + 5 * s, cx + 2 * s, y + 1 * s, sp, c);
				break;
			case "pozione_lucente":
				r.bordoArrotondato(x + 3 * s, y + 6 * s, 9 * s, 9 * s, 4.5 * s, sp, c);
				r.rettangolo(x + 6 * s, y + 2 * s, 3 * s, 4 * s, c);
				r.linea(x + 13 * s, y + 1 * s, x + 13 * s, y + 5 * s, sp, c);
				r.linea(x + 11 * s, y + 3 * s, x + 15 * s, y + 3 * s, sp, c);
				break;
			case "skin3d": // una testa con i "pixel" in rilievo
				r.bordoArrotondato(x + 3 * s, y + 3 * s, 10 * s, 10 * s, 1 * s, sp, c);
				r.rettangolo(x + 1 * s, y + 5 * s, 2 * s, 3 * s, c);
				r.rettangolo(x + 13 * s, y + 8 * s, 2 * s, 3 * s, c);
				r.rettangolo(x + 6 * s, y + 1 * s, 3 * s, 2 * s, c);
				break;
			case "incantesimo": // stellina
				r.linea(cx, y + 1 * s, cx, y + 15 * s, sp, c);
				r.linea(x + 1 * s, cy, x + 15 * s, cy, sp, c);
				r.linea(x + 4 * s, y + 4 * s, x + 12 * s, y + 12 * s, sp * 0.7, c);
				r.linea(x + 12 * s, y + 4 * s, x + 4 * s, y + 12 * s, sp * 0.7, c);
				break;
			case "mantello":
				r.linea(x + 4 * s, y + 2 * s, x + 12 * s, y + 2 * s, sp, c);
				r.linea(x + 4 * s, y + 2 * s, x + 2 * s, y + 14 * s, sp, c);
				r.linea(x + 12 * s, y + 2 * s, x + 14 * s, y + 14 * s, sp, c);
				r.linea(x + 2 * s, y + 14 * s, x + 14 * s, y + 14 * s, sp, c);
				break;
			case "nametag": // un'etichetta
				r.bordoArrotondato(x + 1 * s, y + 4 * s, 14 * s, 6 * s, 2 * s, sp, c);
				r.rettangolo(x + 4 * s, y + 6.5 * s, 8 * s, sp, c);
				r.linea(cx, y + 10 * s, cx, y + 15 * s, sp, c);
				break;
			case "waypoint": // un segnaposto
				r.bordoArrotondato(x + 4 * s, y + 1 * s, 8 * s, 8 * s, 4 * s, sp, c);
				r.linea(x + 5 * s, y + 7 * s, cx, y + 15 * s, sp, c);
				r.linea(x + 11 * s, y + 7 * s, cx, y + 15 * s, sp, c);
				break;
			case "chat": // fumetto
				r.bordoArrotondato(x + 1 * s, y + 2 * s, 14 * s, 9 * s, 2.5 * s, sp, c);
				r.linea(x + 4 * s, y + 11 * s, x + 3 * s, y + 15 * s, sp, c);
				r.linea(x + 3 * s, y + 15 * s, x + 8 * s, y + 11 * s, sp, c);
				break;
			case "tab": // una lista
				for (int i = 0; i < 4; i++) {
					r.rettangolo(x + 1 * s, y + (2 + i * 3.5) * s, 2 * s, 2 * s, c);
					r.rettangolo(x + 5 * s, y + (2.5 + i * 3.5) * s, 10 * s, sp, c);
				}
				break;
			case "contatore": // una pila di oggetti
				for (int i = 0; i < 3; i++) {
					r.bordoArrotondato(x + 2 * s, y + (2 + i * 4.5) * s, 12 * s, 3.5 * s, 1 * s, sp, c);
				}
				break;
			case "saturazione": // una coscia di pollo
				r.bordoArrotondato(x + 5 * s, y + 1 * s, 10 * s, 10 * s, 5 * s, sp, c);
				r.linea(x + 7 * s, y + 9 * s, x + 2 * s, y + 14 * s, sp * 1.3, c);
				break;
			case "combo":
				r.linea(x + 1 * s, y + 4 * s, x + 7 * s, y + 12 * s, sp, c);
				r.linea(x + 7 * s, y + 4 * s, x + 1 * s, y + 12 * s, sp, c);
				r.testoScalato("2", x + 9 * s, y + 5 * s, s * 0.9, c, false);
				break;
			case "clessidra":
				r.linea(x + 3 * s, y + 1.5 * s, x + 13 * s, y + 1.5 * s, sp, c);
				r.linea(x + 3 * s, y + 14.5 * s, x + 13 * s, y + 14.5 * s, sp, c);
				r.linea(x + 4 * s, y + 2 * s, x + 12 * s, y + 14 * s, sp, c);
				r.linea(x + 12 * s, y + 2 * s, x + 4 * s, y + 14 * s, sp, c);
				break;
			case "server":
				r.bordoArrotondato(x + 1 * s, y + 2 * s, 14 * s, 5 * s, 1.5 * s, sp, c);
				r.bordoArrotondato(x + 1 * s, y + 9 * s, 14 * s, 5 * s, 1.5 * s, sp, c);
				r.cerchio(x + 4 * s, y + 4.5 * s, 1 * s, c);
				r.cerchio(x + 4 * s, y + 11.5 * s, 1 * s, c);
				break;
			default:
				r.bordoArrotondato(x + 2 * s, y + 2 * s, 12 * s, 12 * s, 3 * s, sp, c);
		}
	}
}
