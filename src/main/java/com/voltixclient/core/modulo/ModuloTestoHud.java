package com.voltixclient.core.modulo;

import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.config.Opzioni;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.render.RenderBackend;

import java.util.List;

/**
 * Un modulo HUD fatto di righe di testo "Etichetta valore" (es. "FPS 144").
 * L'etichetta è colorata con il colore d'accento, il valore in bianco.
 * Sfondo, ombra e arrotondamento vengono dalla pagina Generale.
 */
public abstract class ModuloTestoHud extends ModuloHud {
	/** Lo stile comune a tutti gli elementi HUD (impostato da VoltixClient all'avvio). */
	public static Opzioni.Generale stile = new Opzioni.Generale();

	private static final int MARGINE = 4;
	private static final int SPAZIO_RIGHE = 2;

	protected final ImpBooleana etichetta = aggiungi(new ImpBooleana("etichetta", true));

	protected ModuloTestoHud(String id, boolean attivoDiBase, double posX, double posY) {
		super(id, attivoDiBase, posX, posY);
	}

	/** Le righe da mostrare: ogni riga è {etichetta, valore}. */
	protected abstract List<String[]> righe(boolean anteprima);

	private String testoRiga(String[] riga) {
		return etichetta.attiva() && !riga[0].isEmpty() ? riga[0] + " " + riga[1] : riga[1];
	}

	@Override
	public int larghezza(RenderBackend r) {
		int max = 0;
		for (String[] riga : righe(true)) {
			max = Math.max(max, r.larghezzaTesto(testoRiga(riga)));
		}
		return max + MARGINE * 2;
	}

	@Override
	public int altezza(RenderBackend r) {
		int n = Math.max(1, righe(true).size());
		return n * r.altezzaTesto() + (n - 1) * SPAZIO_RIGHE + MARGINE * 2 - 1;
	}

	@Override
	public void disegna(RenderBackend r, boolean anteprima) {
		disegnaSfondo(r, larghezza(r), altezza(r));
		int y = MARGINE;
		boolean ombra = stile.ombraTesto.attiva();
		for (String[] riga : righe(anteprima)) {
			int x = MARGINE;
			if (etichetta.attiva() && !riga[0].isEmpty()) {
				x += r.testo(riga[0] + " ", x, y, Colori.accento(), ombra) - (ombra ? 1 : 0);
			}
			r.testo(riga[1], x, y, stile.coloreTesto.colore(), ombra);
			y += r.altezzaTesto() + SPAZIO_RIGHE;
		}
	}

	/** Lo sfondo semitrasparente comune a tutti gli elementi HUD. */
	public static void disegnaSfondo(RenderBackend r, int l, int a) {
		if (stile.sfondoHud.attiva()) {
			int colore = Colori.conAlfa(Colori.BLU_NOTTE, stile.opacitaSfondo.valore() / 100.0);
			r.rettangoloArrotondato(0, 0, l, a, stile.arrotondamento.valore(), colore);
		}
	}
}
