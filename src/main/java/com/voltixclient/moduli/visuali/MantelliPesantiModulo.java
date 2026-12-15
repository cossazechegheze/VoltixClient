package com.voltixclient.moduli.visuali;

import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;

/**
 * Heavy Capes: i mantelli sembrano di stoffa più pesante, si sollevano meno
 * e ondeggiano più piano quando corri.
 */
public class MantelliPesantiModulo extends Modulo {
	private final ImpNumero peso = aggiungi(new ImpNumero("peso", 60, 10, 90, 5));

	public MantelliPesantiModulo() {
		super("mantelli_pesanti", Categoria.VISUALI, false);
	}

	/** Di quanto ridurre i movimenti del mantello (0.1 = quasi fermo, 1 = normale). */
	public float fattore() {
		return (float) (1 - peso.valore() / 100.0);
	}

	@Override
	public String icona() {
		return "mantello";
	}
}
