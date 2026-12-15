package com.voltixclient.core.colore;

/**
 * Colori e piccoli calcoli sui colori.
 *
 * I colori sono numeri "ARGB" scritti in esadecimale: 0xAARRGGBB
 *   AA = trasparenza (00 invisibile, FF pieno), RR = rosso, GG = verde, BB = blu.
 */
public final class Colori {
	/** Azzurro elettrico, il colore di VoltixClient. */
	public static final int AZZURRO = 0xFF38BDF8;
	/** Blu notte, lo sfondo. */
	public static final int BLU_NOTTE = 0xFF0B1120;
	public static final int BIANCO = 0xFFFFFFFF;
	public static final int GRIGIO_CHIARO = 0xFFB8C2D3;
	public static final int GRIGIO = 0xFF6B7487;
	public static final int GRIGIO_SCURO = 0xFF1C2638;
	public static final int CARD = 0xFF131C2E;

	/** Il colore d'accento scelto nella pagina Temi (di base azzurro). */
	private static int accento = AZZURRO;

	private Colori() {
	}

	public static int accento() {
		return accento;
	}

	public static void impostaAccento(int colore) {
		accento = colore | 0xFF000000;
	}

	public static int alfa(int c) {
		return (c >>> 24) & 0xFF;
	}

	public static int rosso(int c) {
		return (c >> 16) & 0xFF;
	}

	public static int verde(int c) {
		return (c >> 8) & 0xFF;
	}

	public static int blu(int c) {
		return c & 0xFF;
	}

	public static int argb(int a, int r, int g, int b) {
		return (limita(a) << 24) | (limita(r) << 16) | (limita(g) << 8) | limita(b);
	}

	private static int limita(int v) {
		return Math.max(0, Math.min(255, v));
	}

	/** Cambia la trasparenza di un colore (alfa da 0.0 a 1.0). */
	public static int conAlfa(int colore, double alfa) {
		return (colore & 0x00FFFFFF) | (limita((int) Math.round(alfa * 255)) << 24);
	}

	/** Moltiplica la trasparenza attuale (utile per le dissolvenze). */
	public static int moltiplicaAlfa(int colore, double fattore) {
		return conAlfa(colore, alfa(colore) / 255.0 * fattore);
	}

	/** Mescola due colori: t=0 -> a, t=1 -> b. */
	public static int mescola(int a, int b, double t) {
		return argb(
			(int) (alfa(a) + (alfa(b) - alfa(a)) * t),
			(int) (rosso(a) + (rosso(b) - rosso(a)) * t),
			(int) (verde(a) + (verde(b) - verde(a)) * t),
			(int) (blu(a) + (blu(b) - blu(a)) * t));
	}

	/** Da colore HSB (tonalità, saturazione, luminosità da 0 a 1) a ARGB. */
	public static int daHsb(float tonalita, float saturazione, float luminosita) {
		return 0xFF000000 | java.awt.Color.HSBtoRGB(tonalita, saturazione, luminosita);
	}

	/** Da ARGB a HSB: restituisce {tonalità, saturazione, luminosità}. */
	public static float[] aHsb(int colore) {
		return java.awt.Color.RGBtoHSB(rosso(colore), verde(colore), blu(colore), null);
	}

	/** Scrive un colore come testo, es. "#38BDF8". */
	public static String esadecimale(int colore) {
		return String.format("#%06X", colore & 0xFFFFFF);
	}
}
