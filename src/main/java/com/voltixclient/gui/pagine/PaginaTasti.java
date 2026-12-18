package com.voltixclient.gui.pagine;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.Testi;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.render.RenderBackend;
import com.voltixclient.core.tasti.Tasti;
import com.voltixclient.gui.Pagina;
import com.voltixclient.gui.componenti.Area;
import com.voltixclient.gui.componenti.Hover;
import com.voltixclient.gui.componenti.Suoni;
import org.lwjgl.input.Keyboard;

/**
 * La pagina "Tasti": clicchi sul tasto e premi quello nuovo.
 * Esc annulla, Backspace toglie il tasto (tranne per il menu, che deve sempre averne uno).
 */
public class PaginaTasti extends Pagina {
	private static final String[] AZIONI = {"menu", "nascondi_hud", "zoom", "freelook", "waypoint"};

	private final Hover hover = new Hover(140);
	private final Area[] aree = new Area[AZIONI.length];
	private Area areaRipristina = new Area(0, 0, 0, 0);
	/** Quale tasto stiamo aspettando (-1 = nessuno). */
	private int inAttesa = -1;

	public PaginaTasti() {
		super("tasti", "tasti");
	}

	private static int leggi(int i) {
		Tasti t = VoltixClient.get().tasti;
		switch (i) {
			case 0:
				return t.menu;
			case 1:
				return t.nascondiHud;
			case 2:
				return t.zoom;
			case 3:
				return t.freelook;
			default:
				return t.waypoint;
		}
	}

	private static void scrivi(int i, int codice) {
		Tasti t = VoltixClient.get().tasti;
		if (i == 0) {
			t.menu = codice;
		} else if (i == 1) {
			t.nascondiHud = codice;
		} else if (i == 2) {
			t.zoom = codice;
		} else if (i == 3) {
			t.freelook = codice;
		} else {
			t.waypoint = codice;
		}
	}

	/** Il nome leggibile di un tasto (es. "RSHIFT"), o "Nessuno". */
	public static String nomeTasto(int codice) {
		if (codice <= 0) {
			return Testi.t("voltix.tasti.nessuno");
		}
		if (codice >= Keyboard.KEYBOARD_SIZE) {
			return "#" + codice; // carattere senza tasto: LWJGL non ha un nome (e chiederlo farebbe chiudere il gioco)
		}
		String nome = Keyboard.getKeyName(codice);
		return nome == null ? "#" + codice : nome;
	}

	@Override
	public void aperta() {
		inAttesa = -1;
	}

	@Override
	public void disegna(RenderBackend r, double x, double y, double l, double a, double mx, double my) {
		titolo(r, nome(), x, y);
		sottotitolo(r, Testi.t("voltix.pagina.tasti.desc"), x, y);

		double lr = Math.min(380, l);
		double ry = y + 46;
		for (int i = 0; i < AZIONI.length; i++) {
			r.rettangoloArrotondato(x, ry, lr, 34, 8, Colori.CARD);
			r.bordoArrotondato(x, ry, lr, 34, 8, 1, Colori.conAlfa(Colori.accento(), inAttesa == i ? 0.5 : 0.10));
			r.testo(Testi.t("voltix.tasti." + AZIONI[i]), x + 12, ry + 8, Colori.BIANCO, false);
			r.testo(r.accorcia(Testi.t("voltix.tasti." + AZIONI[i] + ".desc"), (int) lr - 120), x + 12, ry + 20, Colori.GRIGIO, false);

			// Il "tasto" cliccabile a destra
			String testo = inAttesa == i ? Testi.t("voltix.tasti.premi") : nomeTasto(leggi(i));
			double lt = Math.max(70, r.larghezzaTesto(testo) + 16);
			Area area = new Area(x + lr - lt - 10, ry + 8, lt, 18);
			aree[i] = area;
			double h = hover.valore("tasto" + i, area.contiene(mx, my) || inAttesa == i);
			if (inAttesa == i) {
				// lampeggia piano mentre aspettiamo il nuovo tasto
				double p = (Math.sin(System.nanoTime() / 150_000_000.0) + 1) / 2;
				r.alone(area.x, area.y, area.l, area.a, 5, 3, Colori.conAlfa(Colori.accento(), 0.2 + 0.3 * p));
			}
			r.rettangoloArrotondato(area.x, area.y, area.l, area.a, 5, Colori.mescola(0xFF1A2438, 0xFF24314C, h));
			r.bordoArrotondato(area.x, area.y, area.l, area.a, 5, 1, Colori.conAlfa(Colori.accento(), 0.2 + 0.5 * h));
			r.testo(testo, area.x + (area.l - r.larghezzaTesto(testo)) / 2, area.y + 5,
				inAttesa == i ? Colori.accento() : Colori.BIANCO, false);
			ry += 40;
		}
		r.testo(r.accorcia(Testi.t("voltix.tasti.aiuto"), (int) l), x, ry + 4, Colori.GRIGIO, false);
		areaRipristina = pulsante(r, hover, Testi.t("voltix.tasti.ripristina"), x, y + a - 20, 160, false, mx, my);
	}

	@Override
	public boolean cliccato(double mx, double my, int pulsante) {
		for (int i = 0; i < AZIONI.length; i++) {
			if (aree[i] != null && aree[i].contiene(mx, my)) {
				Suoni.clic();
				inAttesa = inAttesa == i ? -1 : i;
				return true;
			}
		}
		if (areaRipristina.contiene(mx, my)) {
			Suoni.clic();
			VoltixClient.get().tasti.ripristina();
			inAttesa = -1;
			return true;
		}
		inAttesa = -1;
		return false;
	}

	@Override
	public boolean tasto(char carattere, int codice) {
		if (inAttesa < 0) {
			return false;
		}
		if (codice == Keyboard.KEY_ESCAPE) {
			inAttesa = -1; // annulla
		} else if (codice == Keyboard.KEY_BACK || codice == Keyboard.KEY_DELETE) {
			if (inAttesa != 0) {
				scrivi(inAttesa, 0); // nessun tasto
			}
			inAttesa = -1;
		} else if (codice > 0 && codice < Keyboard.KEYBOARD_SIZE) {
			// Solo tasti veri: un carattere senza tasto (codice carattere + 256) non si può
			// controllare con Keyboard.isKeyDown e farebbe chiudere il gioco. Restiamo in attesa.
			scrivi(inAttesa, codice);
			inAttesa = -1;
			Suoni.clic();
		}
		return true;
	}
}
