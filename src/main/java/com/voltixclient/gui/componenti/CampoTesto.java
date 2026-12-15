package com.voltixclient.gui.componenti;

import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.render.RenderBackend;

/** Un campo dove scrivere del testo (ricerca, nome del profilo...). */
public class CampoTesto {
	private static final int LUNGHEZZA_MASSIMA = 32;

	private final String segnaposto;
	private final String icona;
	private String testo = "";
	private boolean attivo = false;
	private Area area = new Area(0, 0, 0, 0);
	private final Hover hover = new Hover(150);

	public CampoTesto(String segnaposto, String icona) {
		this.segnaposto = segnaposto;
		this.icona = icona;
	}

	public String testo() {
		return testo;
	}

	public void impostaTesto(String nuovo) {
		testo = nuovo == null ? "" : nuovo;
	}

	public boolean attivo() {
		return attivo;
	}

	public void impostaAttivo(boolean a) {
		attivo = a;
	}

	public void disegna(RenderBackend r, double x, double y, double l, double a, double mx, double my) {
		area = new Area(x, y, l, a);
		double h = hover.valore(this, attivo || area.contiene(mx, my));
		r.rettangoloArrotondato(x, y, l, a, a / 2.6, Colori.mescola(0xFF0F1729, 0xFF16213A, h));
		r.bordoArrotondato(x, y, l, a, a / 2.6, 1, Colori.conAlfa(Colori.accento(), 0.12 + 0.45 * (attivo ? 1 : h * 0.5)));
		double xt = x + 7;
		if (icona != null) {
			Icone.disegna(r, icona, x + 6 + a * 0.3, y + a / 2, a * 0.5, Colori.GRIGIO);
			xt = x + 9 + a * 0.6;
		}
		double yt = y + (a - 8) / 2;
		int larghezzaMax = (int) (x + l - xt - 6);
		if (testo.isEmpty() && !attivo) {
			r.testo(r.accorcia(segnaposto, larghezzaMax), xt, yt, Colori.GRIGIO, false);
		} else {
			// Mostriamo la parte finale se il testo è troppo lungo.
			String visibile = testo;
			while (r.larghezzaTesto(visibile) > larghezzaMax - 4 && visibile.length() > 0) {
				visibile = visibile.substring(1);
			}
			int lt = r.testo(visibile, xt, yt, Colori.BIANCO, false);
			if (attivo && (System.currentTimeMillis() / 500) % 2 == 0) {
				r.rettangolo(xt + lt + 1, yt - 1, 1, 10, Colori.accento()); // il cursore che lampeggia
			}
		}
	}

	/** Clic: attiva il campo se ci clicchi sopra, lo disattiva se clicchi fuori. */
	public boolean cliccato(double mx, double my) {
		attivo = area.contiene(mx, my);
		return attivo;
	}

	/** Un tasto premuto. Restituisce true se il campo lo ha usato. */
	public boolean tasto(char carattere, int codice) {
		if (!attivo) {
			return false;
		}
		if (codice == 1 || codice == 28) { // Esc o Invio: smettiamo di scrivere
			attivo = false;
			return true;
		}
		if (codice == 14) { // Backspace: cancella l'ultima lettera
			if (!testo.isEmpty()) {
				testo = testo.substring(0, testo.length() - 1);
			}
			return true;
		}
		if (carattere >= 32 && carattere != 127 && carattere != '§' && testo.length() < LUNGHEZZA_MASSIMA) {
			testo += carattere;
			return true;
		}
		return true; // gli altri tasti li "mangiamo" mentre scriviamo
	}
}
