package com.voltixclient.moduli.visuali;

import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;

import java.util.Locale;

/**
 * TNT Countdown: sopra la TNT accesa scrive quanti secondi mancano all'esplosione.
 * Su Hypixel è bloccata dalle regole dei server.
 */
public class TntCountdownModulo extends Modulo {
	private final ImpBooleana colorato = aggiungi(new ImpBooleana("colore_tempo", true));

	public TntCountdownModulo() {
		super("tnt_countdown", Categoria.VISUALI, false);
	}

	/** Il testo da mostrare: 80 tick = "4.00" secondi, colorato dal verde al rosso. */
	public String testo(int tickRimasti, float tickDelta) {
		double secondi = Math.max(0, (tickRimasti - tickDelta) / 20.0);
		String numero = String.format(Locale.ROOT, "%.2f", secondi);
		if (!colorato.attiva()) {
			return numero;
		}
		String colore = secondi > 2.5 ? "§a" : secondi > 1 ? "§6" : "§c";
		return colore + numero;
	}

	@Override
	public String icona() {
		return "tnt";
	}
}
