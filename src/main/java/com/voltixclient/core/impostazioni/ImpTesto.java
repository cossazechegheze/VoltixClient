package com.voltixclient.core.impostazioni;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/**
 * Un testo salvato nella configurazione ma che non compare nella lista delle impostazioni
 * (es. il disegno del mirino, che si cambia con il suo editor).
 */
public class ImpTesto extends Impostazione<String> {
	public ImpTesto(String id, String predefinito) {
		super(id, predefinito);
	}

	@Override
	public boolean visibile() {
		return false;
	}

	@Override
	public JsonElement salva() {
		return new JsonPrimitive(valore);
	}

	@Override
	public void carica(JsonElement json) {
		if (json != null && json.isJsonPrimitive()) {
			valore = json.getAsString();
		}
	}
}
