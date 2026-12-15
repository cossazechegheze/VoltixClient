package com.voltixclient.core.impostazioni;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.voltixclient.core.Testi;

import java.util.Arrays;
import java.util.List;

/** Una scelta tra alcune opzioni (menu a tendina). */
public class ImpModalita extends Impostazione<String> {
	private final List<String> opzioni;

	public ImpModalita(String id, String predefinito, String... opzioni) {
		super(id, predefinito);
		this.opzioni = Arrays.asList(opzioni);
	}

	public List<String> opzioni() {
		return opzioni;
	}

	public boolean is(String opzione) {
		return valore.equals(opzione);
	}

	/** Il nome tradotto di un'opzione (chiave voltix.opz.<opzione>). */
	public static String nomeOpzione(String opzione) {
		return Testi.t("voltix.opz." + opzione);
	}

	@Override
	public JsonElement salva() {
		return new JsonPrimitive(valore);
	}

	@Override
	public void carica(JsonElement json) {
		if (json != null && json.isJsonPrimitive() && opzioni.contains(json.getAsString())) {
			valore = json.getAsString();
		}
	}
}
