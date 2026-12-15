package com.voltixclient.moduli.visuali;

import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;

/**
 * Item Physics: gli oggetti lasciati a terra stanno sdraiati invece di
 * fluttuare e girare, e mentre cadono ruotano. Cambia solo il DISEGNO:
 * l'oggetto si raccoglie esattamente come prima.
 */
public class FisicaOggettiModulo extends Modulo {
	private final ImpNumero velocita = aggiungi(new ImpNumero("velocita_rotazione", 1, 0.5, 3, 0.5));

	public FisicaOggettiModulo() {
		super("fisica_oggetti", Categoria.VISUALI, false);
	}

	public double velocita() {
		return velocita.valore();
	}

	@Override
	public String icona() {
		return "fisica";
	}
}
