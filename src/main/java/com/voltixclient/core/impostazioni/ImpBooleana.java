package com.voltixclient.core.impostazioni;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** Un interruttore acceso/spento. */
public class ImpBooleana extends Impostazione<Boolean> {
	public ImpBooleana(String id, boolean predefinito) {
		super(id, predefinito);
	}

	public boolean attiva() {
		return valore;
	}

	public void inverti() {
		valore = !valore;
	}

	@Override
	public JsonElement salva() {
		return new JsonPrimitive(valore);
	}

	@Override
	public void carica(JsonElement json) {
		if (json != null && json.isJsonPrimitive() && json.getAsJsonPrimitive().isBoolean()) {
			valore = json.getAsBoolean();
		}
	}
}
