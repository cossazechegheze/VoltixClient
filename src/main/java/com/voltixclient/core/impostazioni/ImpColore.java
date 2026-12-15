package com.voltixclient.core.impostazioni;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** Un colore ARGB, scelto con il selettore colore. */
public class ImpColore extends Impostazione<Integer> {
	public ImpColore(String id, int predefinito) {
		super(id, predefinito);
	}

	public int colore() {
		return valore;
	}

	@Override
	public JsonElement salva() {
		return new JsonPrimitive(String.format("#%08X", valore));
	}

	@Override
	public void carica(JsonElement json) {
		if (json == null || !json.isJsonPrimitive()) {
			return;
		}
		try {
			String testo = json.getAsString().replace("#", "");
			valore = (int) Long.parseLong(testo, 16);
		} catch (NumberFormatException e) {
			// Valore rovinato: teniamo quello attuale.
		}
	}
}
