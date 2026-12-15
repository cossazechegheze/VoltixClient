package com.voltixclient.gui;

import com.voltixclient.core.Testi;
import com.voltixclient.core.render.RenderBackend;

/**
 * Una pagina del menu (Mod, Profili, Tasti...).
 * Il menu le chiede di disegnarsi nello spazio a destra della barra laterale.
 */
public abstract class Pagina {
	private final String id;
	private final String icona;

	protected Pagina(String id, String icona) {
		this.id = id;
		this.icona = icona;
	}

	public String id() {
		return id;
	}

	public String icona() {
		return icona;
	}

	/** Il nome nella barra laterale, dal file .lang (voltix.pagina.<id>). */
	public String nome() {
		return Testi.t("voltix.pagina." + id);
	}

	/** Chiamato quando la pagina viene aperta. */
	public void aperta() {
	}

	public abstract void disegna(RenderBackend r, double x, double y, double l, double a, double mx, double my);

	public boolean cliccato(double mx, double my, int pulsante) {
		return false;
	}

	public void rilasciato(double mx, double my, int pulsante) {
	}

	public void rotellina(double mx, double my, int direzione) {
	}

	/** Un tasto premuto: true se la pagina lo ha usato (es. stava scrivendo in un campo). */
	public boolean tasto(char carattere, int codice) {
		return false;
	}

	/** Il titolo grande in alto a sinistra di ogni pagina. */
	protected static void titolo(RenderBackend r, String testo, double x, double y) {
		r.testoScalato("§l" + testo, x, y, 2, com.voltixclient.core.colore.Colori.BIANCO, false);
	}

	/** Il sottotitolo grigio sotto il titolo. */
	protected static void sottotitolo(RenderBackend r, String testo, double x, double y) {
		r.testo(testo, x, y + 21, com.voltixclient.core.colore.Colori.GRIGIO, false);
	}

	/**
	 * Disegna un pulsante arrotondato. 'primario' = azzurro pieno (azione principale),
	 * altrimenti grigio scuro. Restituisce l'area, da controllare al clic.
	 */
	protected static com.voltixclient.gui.componenti.Area pulsante(RenderBackend r, com.voltixclient.gui.componenti.Hover hover,
	                                                                String testo, double x, double y, double l, boolean primario,
	                                                                double mx, double my) {
		com.voltixclient.gui.componenti.Area area = new com.voltixclient.gui.componenti.Area(x, y, l, 18);
		double h = hover.valore(testo + x + y, area.contiene(mx, my));
		int accento = com.voltixclient.core.colore.Colori.accento();
		if (primario) {
			if (h > 0.01) {
				r.alone(x, y, l, 18, 6, 4, com.voltixclient.core.colore.Colori.conAlfa(accento, 0.35 * h));
			}
			r.rettangoloArrotondato(x, y, l, 18, 6, com.voltixclient.core.colore.Colori.mescola(accento, 0xFFFFFFFF, 0.12 * h));
		} else {
			r.rettangoloArrotondato(x, y, l, 18, 6, com.voltixclient.core.colore.Colori.mescola(0xFF1A2438, 0xFF283652, h));
		}
		int colore = primario ? com.voltixclient.core.colore.Colori.BLU_NOTTE : com.voltixclient.core.colore.Colori.GRIGIO_CHIARO;
		String t = r.accorcia(testo, (int) l - 8);
		r.testo(t, x + (l - r.larghezzaTesto(t)) / 2, y + 5, colore, false);
		return area;
	}
}
