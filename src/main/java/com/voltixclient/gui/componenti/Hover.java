package com.voltixclient.gui.componenti;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.anim.Animazione;

import java.util.HashMap;
import java.util.Map;

/**
 * Ricorda un'animazione per ogni elemento (card, pulsante...), così
 * il cambio di colore al passaggio del mouse è morbido e non a scatti.
 *
 * Uso: double h = hover.valore(card, mouseSopra);  // da 0 a 1
 */
public class Hover {
	private final Map<Object, Animazione> animazioni = new HashMap<>();
	private final double durataMs;

	public Hover(double durataMs) {
		this.durataMs = durataMs;
	}

	/** Restituisce un valore da 0 (mouse fuori) a 1 (mouse sopra), animato. */
	public double valore(Object chiave, boolean sopra) {
		Animazione a = animazioni.get(chiave);
		if (a == null) {
			a = new Animazione(sopra ? 1 : 0, durataMs);
			animazioni.put(chiave, a);
		}
		if (!animazioniAttive()) {
			a.imposta(sopra ? 1 : 0);
		} else {
			a.vaiA(sopra ? 1 : 0);
		}
		return a.valore();
	}

	/** Vero se nelle Preferenze le animazioni sono accese. */
	public static boolean animazioniAttive() {
		VoltixClient v = VoltixClient.get();
		return v == null || v.opzioni.preferenze.animazioni.attiva();
	}
}
