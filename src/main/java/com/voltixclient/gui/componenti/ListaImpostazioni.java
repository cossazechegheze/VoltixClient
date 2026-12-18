package com.voltixclient.gui.componenti;

import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.impostazioni.GruppoImpostazioni;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.impostazioni.ImpColore;
import com.voltixclient.core.impostazioni.ImpModalita;
import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.impostazioni.Impostazione;
import com.voltixclient.core.render.RenderBackend;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.List;

/**
 * Disegna le impostazioni di un modulo (o di una pagina) una sotto l'altra:
 *   - ImpBooleana -> interruttore animato
 *   - ImpNumero   -> slider da trascinare
 *   - ImpModalita -> menu a tendina
 *   - ImpColore   -> selettore colore (quadrato, tonalità, trasparenza, colori pronti)
 */
public class ListaImpostazioni {
	private static final int RIGA = 22;
	private static final int[] COLORI_PRONTI = {
		0xFF38BDF8, 0xFF22D3EE, 0xFF34D399, 0xFFA3E635, 0xFFFACC15, 0xFFFB923C,
		0xFFF87171, 0xFFF472B6, 0xFFC084FC, 0xFF818CF8, 0xFFFFFFFF, 0xFF000000};

	/** Una zona cliccabile, ricordata durante il disegno. */
	private static final class Zona {
		final Area area;
		final Impostazione<?> imp;
		final String tipo;
		final int indice;

		Zona(Area area, Impostazione<?> imp, String tipo, int indice) {
			this.area = area;
			this.imp = imp;
			this.tipo = tipo;
			this.indice = indice;
		}
	}

	private final List<Zona> zone = new ArrayList<>();
	private final Hover hover = new Hover(140);
	private final Hover interruttori = new Hover(160);

	private ImpNumero trascinato = null;
	private ImpModalita tendinaAperta = null;
	private ImpColore coloreAperto = null;
	/** Quale parte del selettore colore stiamo trascinando: 0 niente, 1 quadrato, 2 tonalità, 3 trasparenza. */
	private int parteColore = 0;
	private float[] hsb = new float[3];
	private int alfa = 255;
	private Area areaQuadrato;
	private Area areaTonalita;
	private Area areaAlfa;

	/** Disegna la lista e restituisce l'altezza occupata. */
	public double disegna(RenderBackend r, GruppoImpostazioni gruppo, double x, double y, double l, double mx, double my) {
		zone.clear();
		aggiornaTrascinamento(mx, my);
		double cy = y;
		for (Impostazione<?> imp : gruppo.impostazioni()) {
			if (!imp.visibile()) {
				continue;
			}
			if (imp instanceof ImpBooleana) {
				cy += booleana(r, (ImpBooleana) imp, x, cy, l, mx, my);
			} else if (imp instanceof ImpNumero) {
				cy += numero(r, (ImpNumero) imp, x, cy, l, mx, my);
			} else if (imp instanceof ImpModalita) {
				cy += modalita(r, (ImpModalita) imp, x, cy, l, mx, my);
			} else if (imp instanceof ImpColore) {
				cy += colore(r, (ImpColore) imp, x, cy, l, mx, my);
			} else if (imp instanceof com.voltixclient.core.impostazioni.ImpAnteprima) {
				com.voltixclient.core.impostazioni.ImpAnteprima anteprima = (com.voltixclient.core.impostazioni.ImpAnteprima) imp;
				anteprima.disegna(r, x, cy, l);
				cy += anteprima.altezza();
			}
		}
		return cy - y;
	}

	private void sfondoRiga(RenderBackend r, Object chiave, double x, double y, double l, double a, double mx, double my) {
		double h = hover.valore(chiave, Area.dentro(mx, my, x, y, l, a));
		if (h > 0.01) {
			r.rettangoloArrotondato(x - 4, y, l + 8, a, 5, Colori.conAlfa(Colori.BIANCO, 0.04 * h));
		}
	}

	private double booleana(RenderBackend r, ImpBooleana imp, double x, double y, double l, double mx, double my) {
		sfondoRiga(r, imp, x, y, l, RIGA, mx, my);
		r.testo(r.accorcia(imp.nome(), (int) l - 34), x, y + 7, Colori.GRIGIO_CHIARO, false);
		disegnaInterruttore(r, interruttori, imp, imp.attiva(), x + l - 22, y + 5.5);
		zone.add(new Zona(new Area(x - 4, y, l + 8, RIGA), imp, "bool", 0));
		com.voltixclient.sviluppo.Osservatore.bersaglio("imp:" + imp.id(), new Area(x + l - 22, y + 5.5, 22, 11));
		return RIGA;
	}

	/** Un interruttore "a pillola" con il pallino che scorre. */
	public static void disegnaInterruttore(RenderBackend r, Hover anim, Object chiave, boolean acceso, double x, double y) {
		double t = anim.valore(chiave, acceso);
		r.rettangoloArrotondato(x, y, 22, 11, 5.5, Colori.mescola(0xFF2A3550, Colori.accento(), t));
		if (t > 0.05) {
			r.alone(x, y, 22, 11, 5.5, 3, Colori.conAlfa(Colori.accento(), 0.25 * t));
		}
		r.cerchio(x + 5.5 + 11 * t, y + 5.5, 4, Colori.mescola(0xFFB8C2D3, Colori.BIANCO, t));
	}

	private double numero(RenderBackend r, ImpNumero imp, double x, double y, double l, double mx, double my) {
		double a = 30;
		sfondoRiga(r, imp, x, y, l, a, mx, my);
		r.testo(r.accorcia(imp.nome(), (int) l - 40), x, y + 5, Colori.GRIGIO_CHIARO, false);
		String valore = imp.testo();
		r.testo(valore, x + l - r.larghezzaTesto(valore), y + 5, Colori.accento(), false);
		double ys = y + 20;
		double p = imp.percentuale();
		r.rettangoloArrotondato(x, ys, l, 3, 1.5, 0xFF2A3550);
		r.rettangoloArrotondato(x, ys, Math.max(3, l * p), 3, 1.5, Colori.accento());
		boolean attivo = trascinato == imp;
		double h = hover.valore("pomello" + imp.id() + System.identityHashCode(imp), attivo || Area.dentro(mx, my, x, ys - 6, l, 15));
		r.alone(x + l * p - 4.5, ys + 1.5 - 4.5, 9, 9, 4.5, 2 + 2 * h, Colori.conAlfa(Colori.accento(), 0.3 * h));
		r.cerchio(x + l * p, ys + 1.5, 4.5 + h, Colori.BIANCO);
		zone.add(new Zona(new Area(x - 4, ys - 7, l + 8, 17), imp, "num", 0));
		com.voltixclient.sviluppo.Osservatore.bersaglio("cursore:" + imp.id(), new Area(x, ys - 2, l, 7)); // la barra intera: da sinistra (minimo) a destra (massimo)
		return a;
	}

	private double modalita(RenderBackend r, ImpModalita imp, double x, double y, double l, double mx, double my) {
		sfondoRiga(r, imp, x, y, l, RIGA, mx, my);
		double lb = Math.min(110, l * 0.5);
		r.testo(r.accorcia(imp.nome(), (int) (l - lb - 8)), x, y + 7, Colori.GRIGIO_CHIARO, false);
		double bx = x + l - lb;
		boolean aperta = tendinaAperta == imp;
		r.rettangoloArrotondato(bx, y + 3, lb, 16, 5, aperta ? 0xFF1E2A44 : 0xFF182238);
		r.bordoArrotondato(bx, y + 3, lb, 16, 5, 1, Colori.conAlfa(Colori.accento(), aperta ? 0.5 : 0.15));
		r.testo(r.accorcia(ImpModalita.nomeOpzione(imp.valore()), (int) lb - 20), bx + 6, y + 7, Colori.BIANCO, false);
		// la freccetta (chevron)
		double fx = bx + lb - 10;
		double fy = y + 11;
		if (aperta) {
			r.linea(fx - 3, fy + 1.5, fx, fy - 1.5, 1.2, Colori.GRIGIO_CHIARO);
			r.linea(fx, fy - 1.5, fx + 3, fy + 1.5, 1.2, Colori.GRIGIO_CHIARO);
		} else {
			r.linea(fx - 3, fy - 1.5, fx, fy + 1.5, 1.2, Colori.GRIGIO_CHIARO);
			r.linea(fx, fy + 1.5, fx + 3, fy - 1.5, 1.2, Colori.GRIGIO_CHIARO);
		}
		zone.add(new Zona(new Area(bx, y + 3, lb, 16), imp, "mod", 0));
		double a = RIGA;
		if (aperta) {
			double ly = y + RIGA;
			double hl = imp.opzioni().size() * 16 + 4;
			r.rettangoloArrotondato(bx, ly, lb, hl, 5, 0xFF141D31);
			r.bordoArrotondato(bx, ly, lb, hl, 5, 1, Colori.conAlfa(Colori.accento(), 0.25));
			for (int i = 0; i < imp.opzioni().size(); i++) {
				String opz = imp.opzioni().get(i);
				double oy = ly + 2 + i * 16;
				boolean sopra = Area.dentro(mx, my, bx, oy, lb, 16);
				if (sopra) {
					r.rettangoloArrotondato(bx + 2, oy, lb - 4, 16, 4, Colori.conAlfa(Colori.accento(), 0.15));
				}
				int c = imp.is(opz) ? Colori.accento() : Colori.GRIGIO_CHIARO;
				r.testo(r.accorcia(ImpModalita.nomeOpzione(opz), (int) lb - 12), bx + 6, oy + 4, c, false);
				zone.add(new Zona(new Area(bx, oy, lb, 16), imp, "opz", i));
			}
			a += hl + 4;
		}
		return a;
	}

	private double colore(RenderBackend r, ImpColore imp, double x, double y, double l, double mx, double my) {
		sfondoRiga(r, imp, x, y, l, RIGA, mx, my);
		r.testo(r.accorcia(imp.nome(), (int) l - 90), x, y + 7, Colori.GRIGIO_CHIARO, false);
		String hex = Colori.esadecimale(imp.colore());
		r.testo(hex, x + l - 26 - r.larghezzaTesto(hex), y + 7, Colori.GRIGIO, false);
		r.rettangoloArrotondato(x + l - 20, y + 5, 20, 12, 4, 0xFF808080);
		r.rettangoloArrotondato(x + l - 20, y + 5, 20, 12, 4, imp.colore());
		r.bordoArrotondato(x + l - 20, y + 5, 20, 12, 4, 1, Colori.conAlfa(Colori.BIANCO, 0.3));
		zone.add(new Zona(new Area(x - 4, y, l + 8, RIGA), imp, "col", 0));
		if (coloreAperto != imp) {
			return RIGA;
		}
		// --- Selettore colore aperto ---
		double py = y + RIGA + 2;
		double lato = 64;
		int puro = Colori.daHsb(hsb[0], 1, 1);
		// Quadrato: da bianco al colore puro (orizzontale), poi verso il nero (verticale)
		areaQuadrato = new Area(x, py, lato, lato);
		r.gradienteOrizzontale(x, py, lato, lato, Colori.BIANCO, puro);
		r.gradienteVerticale(x, py, lato, lato, 0x00000000, 0xFF000000);
		double sx = x + hsb[1] * lato;
		double sy = py + (1 - hsb[2]) * lato;
		r.bordoArrotondato(sx - 3, sy - 3, 6, 6, 3, 1.2, Colori.BIANCO);
		// Barra della tonalità (arcobaleno)
		double hx = x + lato + 6;
		areaTonalita = new Area(hx, py, 10, lato);
		for (int i = 0; i < 6; i++) {
			r.gradienteVerticale(hx, py + lato * i / 6, 10, lato / 6 + 0.5,
				Colori.daHsb(i / 6f, 1, 1), Colori.daHsb((i + 1) / 6f, 1, 1));
		}
		r.rettangolo(hx - 1, py + hsb[0] * lato - 1, 12, 2, Colori.BIANCO);
		// Barra della trasparenza
		double ax = hx + 16;
		areaAlfa = new Area(ax, py, 10, lato);
		r.rettangolo(ax, py, 10, lato, 0xFF555555);
		r.gradienteVerticale(ax, py, 10, lato, imp.colore() | 0xFF000000, imp.colore() & 0x00FFFFFF);
		r.rettangolo(ax - 1, py + (1 - alfa / 255.0) * lato - 1, 12, 2, Colori.BIANCO);
		// Colori pronti
		double cx0 = ax + 18;
		double spazio = Math.max(0, x + l - cx0);
		int perRiga = Math.max(1, (int) (spazio / 15));
		for (int i = 0; i < COLORI_PRONTI.length; i++) {
			double qx = cx0 + (i % perRiga) * 15;
			double qy = py + (i / perRiga) * 15;
			if (qx + 12 > x + l + 1) {
				continue;
			}
			r.rettangoloArrotondato(qx, qy, 12, 12, 3, COLORI_PRONTI[i]);
			if (Area.dentro(mx, my, qx, qy, 12, 12)) {
				r.bordoArrotondato(qx - 1, qy - 1, 14, 14, 4, 1, Colori.BIANCO);
			}
			zone.add(new Zona(new Area(qx, qy, 12, 12), imp, "pronto", i));
		}
		return RIGA + lato + 8;
	}

	/** Mentre il mouse è tenuto premuto, aggiorna slider e selettore colore. */
	private void aggiornaTrascinamento(double mx, double my) {
		if (!Mouse.isButtonDown(0)) {
			trascinato = null;
			parteColore = 0;
			return;
		}
		if (trascinato != null && lastSlider != null) {
			trascinato.impostaPercentuale(Math.max(0, Math.min(1, (mx - lastSlider.x - 4) / (lastSlider.l - 8))));
		}
		if (coloreAperto != null && parteColore != 0) {
			if (parteColore == 1 && areaQuadrato != null) {
				hsb[1] = (float) limita((mx - areaQuadrato.x) / areaQuadrato.l);
				hsb[2] = (float) (1 - limita((my - areaQuadrato.y) / areaQuadrato.a));
			} else if (parteColore == 2 && areaTonalita != null) {
				hsb[0] = (float) limita((my - areaTonalita.y) / areaTonalita.a);
			} else if (parteColore == 3 && areaAlfa != null) {
				alfa = (int) Math.round(255 * (1 - limita((my - areaAlfa.y) / areaAlfa.a)));
			}
			applicaColore();
		}
	}

	private Area lastSlider = null;

	private static double limita(double v) {
		return Math.max(0, Math.min(1, v));
	}

	private void applicaColore() {
		int rgb = Colori.daHsb(hsb[0], hsb[1], hsb[2]) & 0x00FFFFFF;
		coloreAperto.imposta((alfa << 24) | rgb);
	}

	/** Un clic: restituisce true se ha toccato una delle impostazioni. */
	public boolean cliccato(double mx, double my, int pulsante) {
		if (pulsante != 0) {
			return false;
		}
		if (coloreAperto != null) {
			if (areaQuadrato != null && areaQuadrato.contiene(mx, my)) {
				parteColore = 1;
				return true;
			}
			if (areaTonalita != null && areaTonalita.contiene(mx, my)) {
				parteColore = 2;
				return true;
			}
			if (areaAlfa != null && areaAlfa.contiene(mx, my)) {
				parteColore = 3;
				return true;
			}
		}
		for (Zona z : zone) {
			if (!z.area.contiene(mx, my)) {
				continue;
			}
			switch (z.tipo) {
				case "bool":
					((ImpBooleana) z.imp).inverti();
					Suoni.clic();
					return true;
				case "num":
					trascinato = (ImpNumero) z.imp;
					lastSlider = z.area;
					return true;
				case "mod":
					tendinaAperta = tendinaAperta == z.imp ? null : (ImpModalita) z.imp;
					Suoni.clic();
					return true;
				case "opz":
					ImpModalita m = (ImpModalita) z.imp;
					m.imposta(m.opzioni().get(z.indice));
					tendinaAperta = null;
					Suoni.clic();
					return true;
				case "col":
					if (coloreAperto == z.imp) {
						coloreAperto = null;
					} else {
						coloreAperto = (ImpColore) z.imp;
						hsb = Colori.aHsb(coloreAperto.colore());
						alfa = Colori.alfa(coloreAperto.colore());
					}
					Suoni.clic();
					return true;
				case "pronto":
					ImpColore c = (ImpColore) z.imp;
					c.imposta((Colori.alfa(c.colore()) << 24) | (COLORI_PRONTI[z.indice] & 0x00FFFFFF));
					hsb = Colori.aHsb(c.colore());
					alfa = Colori.alfa(c.colore());
					Suoni.clic();
					return true;
				default:
					return false;
			}
		}
		tendinaAperta = null; // clic fuori: chiudiamo la tendina
		return false;
	}

	/** Chiude tendine e selettori (es. quando si cambia modulo). */
	public void chiudiTutto() {
		tendinaAperta = null;
		coloreAperto = null;
		trascinato = null;
		parteColore = 0;
	}
}
