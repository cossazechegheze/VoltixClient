package com.voltixclient.moduli.visuali;

import com.voltixclient.core.impostazioni.ImpColore;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;

/**
 * Hit Color: quando un giocatore o un mob viene colpito il gioco lo colora
 * di rosso trasparente. Qui puoi scegliere il colore (e quanto è forte).
 * Cambia solo il colore: il gioco mostra comunque quando qualcuno è colpito.
 */
public class ColoreColpoModulo extends Modulo {
	private final ImpColore colore = aggiungi(new ImpColore("colore_colpo", 0x4D38BDF8));

	public ColoreColpoModulo() {
		super("colore_colpo", Categoria.VISUALI, false);
	}

	public int colore() {
		return colore.colore();
	}

	@Override
	public String icona() {
		return "colpo";
	}
}
