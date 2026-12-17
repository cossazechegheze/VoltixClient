package com.voltixclient.core.impostazioni;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.voltixclient.VoltixClient;

/**
 * "Mostra la mia corona" (solo per i developer).
 *
 * Non è un'impostazione salvata sul PC: la scelta vera sta sul server Voltix
 * (così vale anche nel launcher e la vedono tutti). Qui leggiamo e cambiamo quella.
 * Se non sei un developer collegato, la riga non compare proprio.
 * Cambiarla qui tocca SOLO la tua corona: chi ha la corona lo decide il server.
 */
public class ImpCorona extends ImpBooleana {
	public ImpCorona() {
		super("mostra_mia_corona", true);
	}

	@Override
	public boolean visibile() {
		VoltixClient v = VoltixClient.get();
		return v != null && v.server.sonoDeveloper();
	}

	@Override
	public boolean attiva() {
		VoltixClient v = VoltixClient.get();
		return v != null && v.server.miaCoronaVisibile();
	}

	@Override
	public Boolean valore() {
		return attiva();
	}

	@Override
	public void inverti() {
		VoltixClient v = VoltixClient.get();
		if (v != null && v.server.sonoDeveloper()) {
			v.server.impostaCorona(!v.server.miaCoronaVisibile());
		}
	}

	@Override
	public void imposta(Boolean nuovo) {
		// Niente: si cambia solo con l'interruttore (che chiede al server).
	}

	@Override
	public void ripristina() {
		// Niente: "Ripristina" non deve cambiare una scelta salvata sul server.
	}

	@Override
	public JsonElement salva() {
		return JsonNull.INSTANCE;
	}

	@Override
	public void carica(JsonElement json) {
		// Niente da leggere dal file: la scelta sta sul server.
	}
}
