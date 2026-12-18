package com.voltixclient.core.mirino;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Base64;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Il disegno di un mirino: una griglia LATO x LATO di quadratini (pixel).
 * Ogni pixel è un colore ARGB; 0 = vuoto (trasparente).
 *
 * Si può trasformare in un "codice" di testo da copiare e incollare:
 *   VOLTIX-MIRINO-1:<dati compressi in base64>
 */
public final class DisegnoMirino {
	/** Lato della griglia: dispari, così c'è un pixel esattamente al centro. */
	public static final int LATO = 15;
	public static final int CENTRO = LATO / 2;
	private static final String PREFISSO = "VOLTIX-MIRINO-1:";

	private final int[] pixel;

	public DisegnoMirino() {
		this.pixel = new int[LATO * LATO];
	}

	private DisegnoMirino(int[] pixel) {
		this.pixel = pixel;
	}

	public DisegnoMirino copia() {
		return new DisegnoMirino(pixel.clone());
	}

	public int get(int x, int y) {
		return dentro(x, y) ? pixel[y * LATO + x] : 0;
	}

	public void set(int x, int y, int colore) {
		if (dentro(x, y)) {
			pixel[y * LATO + x] = colore;
		}
	}

	public static boolean dentro(int x, int y) {
		return x >= 0 && y >= 0 && x < LATO && y < LATO;
	}

	public boolean vuoto() {
		for (int p : pixel) {
			if (p != 0) {
				return false;
			}
		}
		return true;
	}

	public void pulisci() {
		Arrays.fill(pixel, 0);
	}

	/** Il mirino di partenza: una croce sottile con un buco al centro, bianca. */
	public static DisegnoMirino predefinito() {
		DisegnoMirino d = new DisegnoMirino();
		int b = 0xFFFFFFFF;
		for (int i = 2; i <= 5; i++) {
			d.set(CENTRO - i, CENTRO, b);
			d.set(CENTRO + i, CENTRO, b);
			d.set(CENTRO, CENTRO - i, b);
			d.set(CENTRO, CENTRO + i, b);
		}
		d.set(CENTRO, CENTRO, b);
		return d;
	}

	/** Colora un pixel e i suoi "riflessi" secondo lo specchio scelto. */
	public void dipingi(int x, int y, int colore, Specchio specchio) {
		set(x, y, colore);
		int rx = LATO - 1 - x;
		int ry = LATO - 1 - y;
		if (specchio == Specchio.ORIZZONTALE || specchio == Specchio.QUADRANTI) {
			set(rx, y, colore);
		}
		if (specchio == Specchio.VERTICALE || specchio == Specchio.QUADRANTI) {
			set(x, ry, colore);
		}
		if (specchio == Specchio.QUADRANTI) {
			set(rx, ry, colore);
		}
	}

	/** Una linea dritta da (x1,y1) a (x2,y2) (algoritmo di Bresenham). */
	public void linea(int x1, int y1, int x2, int y2, int colore, Specchio specchio) {
		int dx = Math.abs(x2 - x1);
		int dy = -Math.abs(y2 - y1);
		int sx = x1 < x2 ? 1 : -1;
		int sy = y1 < y2 ? 1 : -1;
		int errore = dx + dy;
		while (true) {
			dipingi(x1, y1, colore, specchio);
			if (x1 == x2 && y1 == y2) {
				break;
			}
			int e2 = 2 * errore;
			if (e2 >= dy) {
				errore += dy;
				x1 += sx;
			}
			if (e2 <= dx) {
				errore += dx;
				y1 += sy;
			}
		}
	}

	/** Il bordo di un cerchio con centro (cx,cy) che passa per (bx,by). */
	public void cerchio(int cx, int cy, int bx, int by, int colore, Specchio specchio) {
		int raggio = (int) Math.round(Math.sqrt((bx - cx) * (bx - cx) + (by - cy) * (by - cy)));
		if (raggio == 0) {
			dipingi(cx, cy, colore, specchio);
			return;
		}
		// Algoritmo del punto medio: un pixel per ogni passo, senza buchi.
		int x = raggio;
		int y = 0;
		int errore = 1 - raggio;
		while (x >= y) {
			int[][] punti = {{x, y}, {y, x}, {-y, x}, {-x, y}, {-x, -y}, {-y, -x}, {y, -x}, {x, -y}};
			for (int[] p : punti) {
				dipingi(cx + p[0], cy + p[1], colore, specchio);
			}
			y++;
			if (errore < 0) {
				errore += 2 * y + 1;
			} else {
				x--;
				errore += 2 * (y - x) + 1;
			}
		}
	}

	/** Quali pixel sono pieni, come testo corto (per le prove): "x,y x,y ...". */
	public String elencoPieni() {
		StringBuilder b = new StringBuilder();
		for (int y = 0; y < LATO; y++) {
			for (int x = 0; x < LATO; x++) {
				if (get(x, y) != 0) {
					b.append(b.length() == 0 ? "" : " ").append(x).append(',').append(y);
				}
			}
		}
		return b.toString();
	}

	// ------------------------------------------------------------------ codice

	public String codice() {
		ByteBuffer dati = ByteBuffer.allocate(pixel.length * 4);
		for (int p : pixel) {
			dati.putInt(p);
		}
		Deflater d = new Deflater(Deflater.BEST_COMPRESSION);
		d.setInput(dati.array());
		d.finish();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] pezzo = new byte[1024];
		while (!d.finished()) {
			out.write(pezzo, 0, d.deflate(pezzo));
		}
		d.end();
		return PREFISSO + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
	}

	/** Legge un codice. Restituisce null se il codice non è valido (incollato male, di un altro programma...). */
	public static DisegnoMirino daCodice(String codice) {
		if (codice == null) {
			return null;
		}
		String c = codice.trim();
		if (!c.startsWith(PREFISSO) || c.length() > 4000) {
			return null;
		}
		try {
			byte[] compressi = Base64.getUrlDecoder().decode(c.substring(PREFISSO.length()));
			Inflater i = new Inflater();
			i.setInput(compressi);
			byte[] dati = new byte[LATO * LATO * 4];
			int letti = 0;
			while (letti < dati.length && !i.finished()) {
				int n = i.inflate(dati, letti, dati.length - letti);
				if (n == 0 && (i.needsInput() || i.needsDictionary())) {
					break;
				}
				letti += n;
			}
			boolean troppo = !i.finished();
			i.end();
			if (letti != dati.length || troppo) {
				return null;
			}
			ByteBuffer b = ByteBuffer.wrap(dati);
			int[] pixel = new int[LATO * LATO];
			for (int k = 0; k < pixel.length; k++) {
				pixel[k] = b.getInt();
			}
			return new DisegnoMirino(pixel);
		} catch (IllegalArgumentException | DataFormatException e) {
			return null;
		}
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof DisegnoMirino && Arrays.equals(pixel, ((DisegnoMirino) o).pixel);
	}

	@Override
	public int hashCode() {
		return Arrays.hashCode(pixel);
	}

	/** Lo specchio del disegno. */
	public enum Specchio {
		NESSUNO, ORIZZONTALE, VERTICALE, QUADRANTI
	}
}
