package com.voltixclient.core.anim;

/**
 * Funzioni di "easing": rendono le animazioni più naturali.
 * Ricevono un numero t da 0 a 1 (inizio -> fine) e restituiscono
 * quanto è avanzata l'animazione, sempre da 0 a 1.
 */
public final class Easing {
	private Easing() {
	}

	/** Lineare: velocità costante. */
	public static double lineare(double t) {
		return t;
	}

	/** Parte veloce e rallenta alla fine (la più usata nei menu). */
	public static double easeOutCubic(double t) {
		double u = 1 - t;
		return 1 - u * u * u;
	}

	/** Parte piano, accelera e poi rallenta. */
	public static double easeInOutCubic(double t) {
		return t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
	}

	/** Limita un numero tra min e max. */
	public static double limita(double valore, double min, double max) {
		return Math.max(min, Math.min(max, valore));
	}
}
