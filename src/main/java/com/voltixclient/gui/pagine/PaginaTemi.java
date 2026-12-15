package com.voltixclient.gui.pagine;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.Testi;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.impostazioni.ImpColore;
import com.voltixclient.core.render.RenderBackend;
import com.voltixclient.gui.Pagina;
import com.voltixclient.gui.componenti.Area;
import com.voltixclient.gui.componenti.Hover;
import com.voltixclient.gui.componenti.ListaImpostazioni;
import com.voltixclient.gui.componenti.Suoni;

/**
 * La pagina "Temi": scegli il colore principale (accento) di VoltixClient.
 * Ci sono dei temi pronti e, sotto, il selettore per un colore tutto tuo.
 */
public class PaginaTemi extends Pagina {
	/** I temi pronti: id (per il nome nel .lang) e colore. */
	private static final String[] ID = {"azzurro", "ciano", "smeraldo", "lime", "ambra", "arancio", "rosso", "rosa", "viola", "indaco"};
	private static final int[] COLORI = {0xFF38BDF8, 0xFF22D3EE, 0xFF34D399, 0xFFA3E635, 0xFFFACC15,
		0xFFFB923C, 0xFFF87171, 0xFFF472B6, 0xFFC084FC, 0xFF818CF8};

	private final Hover hover = new Hover(150);
	private final ListaImpostazioni lista = new ListaImpostazioni();
	private final Area[] aree = new Area[ID.length];
	private Area areaLista = new Area(0, 0, 0, 0);

	public PaginaTemi() {
		super("temi", "temi");
	}

	private static ImpColore accento() {
		return VoltixClient.get().opzioni.tema.accento;
	}

	@Override
	public void aperta() {
		lista.chiudiTutto();
	}

	@Override
	public void disegna(RenderBackend r, double x, double y, double l, double a, double mx, double my) {
		titolo(r, nome(), x, y);
		sottotitolo(r, Testi.t("voltix.pagina.temi.desc"), x, y);

		// Griglia dei temi pronti: 5 per riga
		int perRiga = 5;
		double spazio = 8;
		double lc = Math.min(96, (l - spazio * (perRiga - 1)) / perRiga);
		double ac = 54;
		double gy = y + 46;
		for (int i = 0; i < ID.length; i++) {
			double cx = x + (i % perRiga) * (lc + spazio);
			double cy = gy + (i / perRiga) * (ac + spazio);
			Area area = new Area(cx, cy, lc, ac);
			aree[i] = area;
			boolean scelto = (accento().colore() & 0x00FFFFFF) == (COLORI[i] & 0x00FFFFFF);
			double h = hover.valore("tema" + i, area.contiene(mx, my) || scelto);
			if (scelto) {
				r.alone(cx, cy, lc, ac, 8, 5, Colori.conAlfa(COLORI[i], 0.3));
			}
			r.rettangoloArrotondato(cx, cy, lc, ac, 8, Colori.mescola(Colori.CARD, 0xFF18233A, h));
			r.bordoArrotondato(cx, cy, lc, ac, 8, 1, Colori.conAlfa(COLORI[i], scelto ? 0.9 : 0.15 + 0.4 * h));
			// piccola anteprima: una "card" con il pulsante colorato
			r.rettangoloArrotondato(cx + 8, cy + 8, lc - 16, 6, 3, Colori.conAlfa(COLORI[i], 0.25));
			r.rettangoloArrotondato(cx + 8, cy + 18, (lc - 16) * 0.6, 10, 4, COLORI[i]);
			String nome = Testi.t("voltix.tema." + ID[i]);
			r.testo(r.accorcia(nome, (int) lc - 10), cx + 8, cy + 36, scelto ? COLORI[i] : Colori.GRIGIO_CHIARO, false);
		}

		// Colore personalizzato
		double py = gy + 2 * (ac + spazio) + 10;
		r.testo(Testi.t("voltix.temi.personalizzato"), x, py, Colori.GRIGIO, false);
		double lr = Math.min(360, l - 24);
		r.rettangoloArrotondato(x, py + 12, lr + 24, a - (py + 12 - y), 9, Colori.CARD);
		areaLista = new Area(x, py + 12, lr + 24, a - (py + 12 - y));
		lista.disegna(r, VoltixClient.get().opzioni.tema, x + 12, py + 20, lr, mx, my);
	}

	@Override
	public boolean cliccato(double mx, double my, int pulsante) {
		for (int i = 0; i < ID.length; i++) {
			if (aree[i] != null && aree[i].contiene(mx, my)) {
				Suoni.clic();
				accento().imposta(COLORI[i]);
				Colori.impostaAccento(COLORI[i]);
				return true;
			}
		}
		return areaLista.contiene(mx, my) && lista.cliccato(mx, my, pulsante);
	}
}
