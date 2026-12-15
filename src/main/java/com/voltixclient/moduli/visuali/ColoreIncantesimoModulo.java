package com.voltixclient.moduli.visuali;

import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.impostazioni.ImpColore;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;

/** Glint Color: cambia il colore del luccichio degli oggetti e delle armature incantate. */
public class ColoreIncantesimoModulo extends Modulo {
	private final ImpColore colore = aggiungi(new ImpColore("colore_luccichio", 0xFF38BDF8));
	private final ImpBooleana arcobaleno = aggiungi(new ImpBooleana("arcobaleno", false));

	public ColoreIncantesimoModulo() {
		super("colore_incantesimo", Categoria.VISUALI, false);
	}

	/** Il colore in questo momento (se "arcobaleno" cambia piano piano). */
	public int colore() {
		if (arcobaleno.attiva()) {
			float tonalita = (System.currentTimeMillis() % 6000L) / 6000f;
			return 0xFF000000 | (java.awt.Color.HSBtoRGB(tonalita, 0.7f, 1f) & 0xFFFFFF);
		}
		return colore.colore();
	}

	@Override
	public String icona() {
		return "incantesimo";
	}
}
