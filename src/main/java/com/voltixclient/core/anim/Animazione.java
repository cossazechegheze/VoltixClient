package com.voltixclient.core.anim;

/**
 * Un valore che si muove in modo morbido verso un obiettivo.
 *
 * Usa il tempo reale (System.nanoTime) e non i tick del gioco, così
 * l'animazione è fluida anche a 144 FPS e dura sempre lo stesso tempo.
 *
 * Esempio:
 *   Animazione a = new Animazione(0, 180);  // parte da 0, dura 180 ms
 *   a.vaiA(1);                                // inizia ad andare verso 1
 *   double v = a.valore();                    // da chiamare a ogni frame
 */
public class Animazione {
	private double inizio;
	private double fine;
	private long tempoInizio;
	private final double durataMs;

	public Animazione(double valoreIniziale, double durataMs) {
		this.inizio = valoreIniziale;
		this.fine = valoreIniziale;
		this.durataMs = durataMs;
		this.tempoInizio = System.nanoTime();
	}

	/** Fa partire l'animazione dal valore attuale verso un nuovo obiettivo. */
	public void vaiA(double obiettivo) {
		if (obiettivo == fine) {
			return;
		}
		inizio = valore();
		fine = obiettivo;
		tempoInizio = System.nanoTime();
	}

	/** Salta subito al valore, senza animazione. */
	public void imposta(double v) {
		inizio = v;
		fine = v;
	}

	public double obiettivo() {
		return fine;
	}

	/** Quanto manca alla fine, da 0 (appena iniziata) a 1 (finita). */
	public double avanzamento() {
		double passati = (System.nanoTime() - tempoInizio) / 1_000_000.0;
		return Easing.limita(passati / durataMs, 0, 1);
	}

	/** Il valore in questo momento (con easing ease-out cubic). */
	public double valore() {
		double t = Easing.easeOutCubic(avanzamento());
		return inizio + (fine - inizio) * t;
	}

	public boolean finita() {
		return avanzamento() >= 1;
	}
}
