package com.voltixclient.moduli.hud;

import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.impostazioni.ImpModalita;
import com.voltixclient.core.modulo.ModuloTestoHud;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/** Mostra l'ora reale del computer. */
public class OrologioModulo extends ModuloTestoHud {
	private final ImpModalita formato = aggiungi(new ImpModalita("formato", "24h", "24h", "12h"));
	private final ImpBooleana secondi = aggiungi(new ImpBooleana("secondi", false));

	public OrologioModulo() {
		super("orologio", false, 0.90, 0.01);
	}

	@Override
	protected List<String[]> righe(boolean anteprima) {
		String schema = formato.is("24h") ? "HH:mm" : "hh:mm";
		if (secondi.attiva()) {
			schema += ":ss";
		}
		if (formato.is("12h")) {
			schema += " a";
		}
		String ora = new SimpleDateFormat(schema).format(new Date());
		return Collections.singletonList(new String[]{"", ora});
	}

	@Override
	public String icona() {
		return "orologio";
	}
}
