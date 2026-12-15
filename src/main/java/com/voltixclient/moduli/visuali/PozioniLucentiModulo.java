package com.voltixclient.moduli.visuali;

import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;

/**
 * Shiny Pots: le pozioni brillano con il luccichio degli oggetti incantati,
 * colorato come la pozione (rosso per la cura, azzurro per la velocità...).
 */
public class PozioniLucentiModulo extends Modulo {
	private final ImpBooleana coloreDellaPozione = aggiungi(new ImpBooleana("colore_pozione", true));

	public PozioniLucentiModulo() {
		super("pozioni_lucenti", Categoria.VISUALI, false);
	}

	public boolean usaColorePozione() {
		return coloreDellaPozione.attiva();
	}

	@Override
	public String icona() {
		return "pozione_lucente";
	}
}
