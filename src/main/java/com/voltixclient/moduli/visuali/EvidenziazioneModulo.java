package com.voltixclient.moduli.visuali;

import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.impostazioni.ImpColore;
import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;

/** Cambia colore e spessore del contorno del blocco che stai guardando. */
public class EvidenziazioneModulo extends Modulo {
	private final ImpColore colore = aggiungi(new ImpColore("colore", Colori.conAlfa(Colori.AZZURRO, 0.8)));
	private final ImpNumero spessore = aggiungi(new ImpNumero("spessore", 3, 1, 6, 0.5));

	public EvidenziazioneModulo() {
		super("evidenziazione", Categoria.VISUALI, false);
	}

	public int colore() {
		return colore.colore();
	}

	public float spessore() {
		return spessore.valore().floatValue();
	}

	@Override
	public String icona() {
		return "blocco";
	}
}
