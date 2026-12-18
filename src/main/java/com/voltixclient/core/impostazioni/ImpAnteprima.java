package com.voltixclient.core.impostazioni;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.voltixclient.core.render.RenderBackend;

/**
 * Non è una scelta: è un riquadro di anteprima che compare tra le impostazioni di una mod
 * (es. Hurt Cam mostra quanto si inclina la visuale). Non si salva.
 */
public abstract class ImpAnteprima extends Impostazione<Boolean> {
	protected ImpAnteprima(String id) {
		super(id, true);
	}

	/** Quanto è alto il riquadro. */
	public abstract double altezza();

	/** Disegna l'anteprima nella riga (x, y) larga l. */
	public abstract void disegna(RenderBackend r, double x, double y, double l);

	@Override
	public void imposta(Boolean nuovo) {
	}

	@Override
	public void ripristina() {
	}

	@Override
	public JsonElement salva() {
		return JsonNull.INSTANCE;
	}

	@Override
	public void carica(JsonElement json) {
	}
}
