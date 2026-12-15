package com.voltixclient.moduli.hud;

import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.modulo.ModuloTestoHud;
import com.voltixclient.moduli.ContatoreClick;

import java.util.Collections;
import java.util.List;

/** Mostra i click al secondo, sinistro e destro. */
public class CpsModulo extends ModuloTestoHud {
	private final ImpBooleana destro = aggiungi(new ImpBooleana("mostra_destro", true));

	public CpsModulo() {
		super("cps", true, 0.005, 0.075);
	}

	@Override
	protected List<String[]> righe(boolean anteprima) {
		String valore = destro.attiva()
			? ContatoreClick.cpsSinistro() + " | " + ContatoreClick.cpsDestro()
			: String.valueOf(ContatoreClick.cpsSinistro());
		return Collections.singletonList(new String[]{"CPS", valore});
	}

	@Override
	public String icona() {
		return "cps";
	}
}
