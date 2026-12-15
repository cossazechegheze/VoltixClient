package com.voltixclient.core.impostazioni;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Un gruppo di impostazioni con un nome. I moduli sono gruppi, e anche
 * le pagine "Generale", "Preferenze" e "Menu principale" usano un gruppo.
 */
public class GruppoImpostazioni {
	private final String id;
	private final List<Impostazione<?>> impostazioni = new ArrayList<>();

	public GruppoImpostazioni(String id) {
		this.id = id;
	}

	public String id() {
		return id;
	}

	/** Aggiunge un'impostazione e la restituisce (comodo per scrivere meno codice). */
	protected <I extends Impostazione<?>> I aggiungi(I impostazione) {
		impostazioni.add(impostazione);
		return impostazione;
	}

	public List<Impostazione<?>> impostazioni() {
		return Collections.unmodifiableList(impostazioni);
	}

	public JsonObject salvaImpostazioni() {
		JsonObject json = new JsonObject();
		for (Impostazione<?> imp : impostazioni) {
			json.add(imp.id(), imp.salva());
		}
		return json;
	}

	public void caricaImpostazioni(JsonObject json) {
		if (json == null) {
			return;
		}
		for (Impostazione<?> imp : impostazioni) {
			if (json.has(imp.id())) {
				imp.carica(json.get(imp.id()));
			}
		}
	}

	public void ripristinaTutto() {
		for (Impostazione<?> imp : impostazioni) {
			imp.ripristina();
		}
	}
}
