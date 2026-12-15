package com.voltixclient.gui.pagine;

import com.voltixclient.core.Testi;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.impostazioni.GruppoImpostazioni;
import com.voltixclient.core.render.RenderBackend;
import com.voltixclient.gui.Pagina;
import com.voltixclient.gui.componenti.Area;
import com.voltixclient.gui.componenti.Hover;
import com.voltixclient.gui.componenti.ListaImpostazioni;
import com.voltixclient.gui.componenti.Suoni;

/**
 * Una pagina semplice che mostra un gruppo di impostazioni
 * (usata per Generale, Menu principale e Preferenze).
 */
public class PaginaImpostazioni extends Pagina {
	private final GruppoImpostazioni gruppo;
	private final ListaImpostazioni lista = new ListaImpostazioni();
	private final Hover hover = new Hover(140);
	private Area areaRipristina = new Area(0, 0, 0, 0);
	private Area areaLista = new Area(0, 0, 0, 0);
	private double scorrimento = 0;
	private double massimo = 0;

	public PaginaImpostazioni(String id, String icona, GruppoImpostazioni gruppo) {
		super(id, icona);
		this.gruppo = gruppo;
	}

	@Override
	public void aperta() {
		lista.chiudiTutto();
		scorrimento = 0;
	}

	@Override
	public void disegna(RenderBackend r, double x, double y, double l, double a, double mx, double my) {
		titolo(r, nome(), x, y);
		sottotitolo(r, Testi.t("voltix.pagina." + id() + ".desc"), x, y);

		// Il riquadro con le impostazioni (largo al massimo 360, per leggerlo bene)
		double lr = Math.min(360, l - 24);
		double ya = y + 44;
		double aa = a - 44 - 28;
		r.rettangoloArrotondato(x, ya, lr + 24, aa, 9, Colori.CARD);
		r.bordoArrotondato(x, ya, lr + 24, aa, 9, 1, Colori.conAlfa(Colori.accento(), 0.10));
		areaLista = new Area(x, ya, lr + 24, aa);

		r.inizioRitaglio(x, ya + 4, lr + 24, aa - 8);
		double altezza = lista.disegna(r, gruppo, x + 12, ya + 10 - scorrimento, lr, mx, my);
		r.fineRitaglio();
		massimo = Math.max(0, altezza + 20 - aa);
		scorrimento = Math.max(0, Math.min(massimo, scorrimento));

		areaRipristina = pulsante(r, hover, Testi.t("voltix.mod.ripristina"), x, y + a - 20, 160, false, mx, my);
	}

	@Override
	public boolean cliccato(double mx, double my, int pulsante) {
		if (areaRipristina.contiene(mx, my)) {
			Suoni.clic();
			gruppo.ripristinaTutto();
			lista.chiudiTutto();
			return true;
		}
		return areaLista.contiene(mx, my) && lista.cliccato(mx, my, pulsante);
	}

	@Override
	public void rotellina(double mx, double my, int direzione) {
		scorrimento = Math.max(0, Math.min(massimo, scorrimento - direzione * 24));
	}
}
