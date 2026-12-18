package com.voltixclient.moduli.visuali;

import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.impostazioni.ImpColore;
import com.voltixclient.core.impostazioni.ImpListaTesti;
import com.voltixclient.core.impostazioni.ImpModalita;
import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.impostazioni.ImpTesto;
import com.voltixclient.core.mirino.DisegnoMirino;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;
import com.voltixclient.core.render.RenderBackend;
import net.minecraft.client.MinecraftClient;

/**
 * Il mirino personalizzato.
 *  - "Usa mirino personalizzato" spento: una forma semplice (croce, punto, cerchio...).
 *  - acceso: il disegno fatto nell'editor (pagina "Mirino" del menu), pixel per pixel.
 * Il disegno si disegna in pixel VERI dello schermo, centrato: è identico a ogni scala GUI.
 */
public class MirinoModulo extends Modulo {
	private final ImpBooleana personalizzato = aggiungi(new ImpBooleana("usa_mirino_personalizzato", false));
	private final ImpModalita forma = aggiungi(new ImpModalita("forma", "croce", "croce", "punto", "cerchio", "croce_punto"));
	private final ImpColore colore = aggiungi(new ImpColore("colore", Colori.AZZURRO));
	private final ImpNumero dimensione = aggiungi(new ImpNumero("dimensione", 5, 2, 12, 1));
	private final ImpNumero spessore = aggiungi(new ImpNumero("spessore", 1, 0.5, 3, 0.5));
	private final ImpNumero distanza = aggiungi(new ImpNumero("distanza", 2, 0, 6, 1));
	/** Quanti pixel veri dello schermo è grande ogni quadratino del disegno. */
	private final ImpNumero dimensionePixel = aggiungi(new ImpNumero("dimensione_pixel", 2, 1, 6, 1));
	private final ImpNumero opacita = aggiungi(new ImpNumero("opacita", 100, 10, 100, 5));
	private final ImpBooleana contorno = aggiungi(new ImpBooleana("contorno", true));
	private final ImpBooleana terzaPersona = aggiungi(new ImpBooleana("mostra_terza_persona", true));
	/** Colore della penna nell'editor (compare solo nella pagina Mirino). */
	private final ImpColore colorePenna = aggiungi(new ImpColore("colore_penna", 0xFFFFFFFF) {
		@Override
		public boolean visibile() {
			return soloEditor;
		}
	});
	private final ImpTesto disegno = aggiungi(new ImpTesto("disegno", DisegnoMirino.predefinito().codice()));
	private final ImpListaTesti salvati = aggiungi(new ImpListaTesti("mirini_salvati", 12));

	/** Vero mentre la pagina Mirino disegna le sue impostazioni (così "colore penna" compare solo lì). */
	public static boolean soloEditor = false;

	private String ultimoCodice = null;
	private DisegnoMirino disegnoLetto = DisegnoMirino.predefinito();

	public MirinoModulo() {
		super("mirino", Categoria.VISUALI, false);
	}

	public ImpBooleana personalizzato() {
		return personalizzato;
	}

	public ImpColore colorePenna() {
		return colorePenna;
	}

	public ImpListaTesti salvati() {
		return salvati;
	}

	/** Le impostazioni che compaiono nella pagina dell'editor. */
	public java.util.List<com.voltixclient.core.impostazioni.Impostazione<?>> impostazioniEditor() {
		java.util.List<com.voltixclient.core.impostazioni.Impostazione<?>> l = new java.util.ArrayList<>();
		l.add(colorePenna);
		l.add(dimensionePixel);
		l.add(opacita);
		l.add(contorno);
		l.add(terzaPersona);
		return l;
	}

	/** Il disegno attuale (una copia: cambiarla non cambia il mirino finché non chiami impostaDisegno). */
	public DisegnoMirino disegno() {
		if (!disegno.valore().equals(ultimoCodice)) {
			ultimoCodice = disegno.valore();
			DisegnoMirino d = DisegnoMirino.daCodice(ultimoCodice);
			disegnoLetto = d != null ? d : DisegnoMirino.predefinito();
		}
		return disegnoLetto.copia();
	}

	public void impostaDisegno(DisegnoMirino d) {
		disegno.imposta(d.codice());
	}

	/** In terza persona (F5) il mirino si vede? */
	public boolean visibileOra() {
		return terzaPersona.attiva() || MinecraftClient.getInstance().options.perspective == 0;
	}

	/** Disegna il mirino centrato in (cx, cy) (coordinate della scala GUI di Minecraft). */
	public void disegna(RenderBackend r, double cx, double cy, int scalaGui) {
		if (!visibileOra()) {
			return;
		}
		if (personalizzato.attiva()) {
			MinecraftClient mc = MinecraftClient.getInstance();
			r.salva();
			r.scala(1.0 / scalaGui); // da qui in poi 1 unità = 1 pixel vero
			disegnaPixel(r, disegno(), mc.width, mc.height, dimensionePixel.intero(), opacita.valore() / 100.0, contorno.attiva());
			r.ripristina();
			return;
		}
		if (contorno.attiva()) {
			disegnaForma(r, cx, cy, spessore.valore() + 1, 0xA0000000);
		}
		disegnaForma(r, cx, cy, spessore.valore(), colore.colore());
	}

	/**
	 * Disegna il disegno in pixel veri, centrato in una finestra larga w e alta h.
	 * Il pixel centrale del disegno cade esattamente al centro (come il mirino di Minecraft).
	 */
	public static void disegnaPixel(RenderBackend r, DisegnoMirino d, int w, int h, int s, double opacita, boolean contorno) {
		int lato = DisegnoMirino.LATO;
		int x0 = (w - lato * s) / 2;
		int y0 = (h - lato * s) / 2;
		if (contorno) {
			int nero = Colori.conAlfa(0xFF000000, 0.63 * opacita);
			for (int y = 0; y < lato; y++) {
				for (int x = 0; x < lato; x++) {
					if (d.get(x, y) != 0) {
						r.rettangolo(x0 + x * s - 1, y0 + y * s - 1, s + 2, s + 2, nero);
					}
				}
			}
		}
		for (int y = 0; y < lato; y++) {
			for (int x = 0; x < lato; x++) {
				int c = d.get(x, y);
				if (c != 0) {
					double alfa = ((c >>> 24) / 255.0) * opacita;
					r.rettangolo(x0 + x * s, y0 + y * s, s, s, Colori.conAlfa(c | 0xFF000000, alfa));
				}
			}
		}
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
