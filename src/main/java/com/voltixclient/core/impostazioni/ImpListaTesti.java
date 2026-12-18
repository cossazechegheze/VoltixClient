package com.voltixclient.core.impostazioni;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.List;

/** Una lista di testi salvata nella configurazione, non mostrata nella lista (es. i mirini salvati). */
public class ImpListaTesti extends Impostazione<List<String>> {
	private final int massimo;

	public ImpListaTesti(String id, int massimo) {
		super(id, new ArrayList<>());
		this.massimo = massimo;
		this.valore = new ArrayList<>();
	}

	@Override
	public boolean visibile() {
		return false;
	}

	public int massimo() {
		return massimo;
	}

	/** Aggiunge in fondo (se c'è posto e non c'è già). */
	public boolean aggiungi(String testo) {
		if (valore.size() >= massimo || valore.contains(testo)) {
			return false;
		}
		List<String> nuova = new ArrayList<>(valore);
		nuova.add(testo);
		imposta(nuova);
		return true;
	}

	public void togli(int indice) {
		if (indice >= 0 && indice < valore.size()) {
			List<String> nuova = new ArrayList<>(valore);
			nuova.remove(indice);
			imposta(nuova);
		}
	}

	@Override
	public void ripristina() {
		// "Ripristina" non cancella i mirini salvati: li togli tu con il cestino.
	}

	@Override
	public JsonElement salva() {
		JsonArray a = new JsonArray();
		for (String s : valore) {
			a.add(new JsonPrimitive(s));
		}
		return a;
	}

	@Override
	public void carica(JsonElement json) {
		if (json == null || !json.isJsonArray()) {
			return;
		}
		List<String> lista = new ArrayList<>();
		for (JsonElement e : json.getAsJsonArray()) {
			if (e.isJsonPrimitive() && lista.size() < massimo) {
				lista.add(e.getAsString());
			}
		}
		valore = lista;
	}
}
