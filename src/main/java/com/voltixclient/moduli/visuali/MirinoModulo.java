package com.voltixclient.moduli.visuali;

import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.impostazioni.ImpColore;
import com.voltixclient.core.impostazioni.ImpModalita;
import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;
import com.voltixclient.core.render.RenderBackend;

/** Un mirino personalizzato: forma, colore e dimensione a scelta. */
public class MirinoModulo extends Modulo {
	private final ImpModalita forma = aggiungi(new ImpModalita("forma", "croce", "croce", "punto", "cerchio", "croce_punto"));
	private final ImpColore colore = aggiungi(new ImpColore("colore", Colori.AZZURRO));
	private final ImpNumero dimensione = aggiungi(new ImpNumero("dimensione", 5, 2, 12, 1));
	private final ImpNumero spessore = aggiungi(new ImpNumero("spessore", 1, 0.5, 3, 0.5));
	private final ImpNumero distanza = aggiungi(new ImpNumero("distanza", 2, 0, 6, 1));
	private final ImpBooleana contorno = aggiungi(new ImpBooleana("contorno", true));

	public MirinoModulo() {
		super("mirino", Categoria.VISUALI, false);
	}

	/** Disegna il mirino centrato in (cx, cy). */
	public void disegna(RenderBackend r, double cx, double cy) {
		if (contorno.attiva()) {
			disegnaForma(r, cx, cy, spessore.valore() + 1, 0xA0000000);
		}
		disegnaForma(r, cx, cy, spessore.valore(), colore.colore());
	}

	private void disegnaForma(RenderBackend r, double cx, double cy, double sp, int c) {
		double d = dimensione.valore();
		double g = distanza.valore();
		if (forma.is("croce") || forma.is("croce_punto")) {
			r.rettangolo(cx - g - d, cy - sp / 2, d, sp, c); // sinistra
			r.rettangolo(cx + g, cy - sp / 2, d, sp, c);     // destra
			r.rettangolo(cx - sp / 2, cy - g - d, sp, d, c); // sopra
			r.rettangolo(cx - sp / 2, cy + g, sp, d, c);     // sotto
		}
		if (forma.is("punto") || forma.is("croce_punto")) {
			r.cerchio(cx, cy, Math.max(1, sp), c);
		}
		if (forma.is("cerchio")) {
			r.bordoArrotondato(cx - d, cy - d, d * 2, d * 2, d, sp, c);
		}
	}

	@Override
	public String icona() {
		return "mirino";
	}
}
