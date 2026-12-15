package com.voltixclient.moduli.utilita;

import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;

/**
 * Tab Editor: cambia l'aspetto della lista dei giocatori (tasto Tab).
 *  - il ping scritto in numeri invece delle "tacche";
 *  - quanto è scuro lo sfondo;
 *  - nascondi intestazione e piè di pagina del server.
 * Mostra solo informazioni che il gioco ti dà già.
 */
public class TabModulo extends Modulo {
	private final ImpBooleana pingNumero = aggiungi(new ImpBooleana("ping_numero", true));
	private final ImpNumero opacita = aggiungi(new ImpNumero("opacita_tab", 50, 0, 100, 5));
	private final ImpBooleana nascondiTesti = aggiungi(new ImpBooleana("nascondi_intestazione", false));

	public TabModulo() {
		super("tab", Categoria.UTILITA, false);
	}

	public boolean pingNumero() {
		return attivo() && pingNumero.attiva();
	}

	public boolean nascondiTesti() {
		return attivo() && nascondiTesti.attiva();
	}

	/** Cambia la trasparenza dei rettangoli di sfondo della lista. */
	public int coloreSfondo(int originale) {
		if (!attivo()) {
			return originale;
		}
		int alfa = (int) Math.round((originale >>> 24 & 0xFF) * (opacita.valore() / 50.0));
		return Math.max(0, Math.min(255, alfa)) << 24 | (originale & 0xFFFFFF);
	}

	/** Colore del numero del ping: verde (veloce), giallo, rosso (lento). */
	public static int colorePing(int ms) {
		if (ms < 0) {
			return 0xFF888888;
		}
		return ms < 100 ? 0xFF55FF55 : ms < 200 ? 0xFFFFFF55 : ms < 400 ? 0xFFFFAA00 : 0xFFFF5555;
	}

	@Override
	public String icona() {
		return "tab";
	}
}
