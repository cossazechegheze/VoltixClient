package com.voltixclient.gui.pagine;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.Testi;
import com.voltixclient.core.anim.Animazione;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;
import com.voltixclient.core.render.RenderBackend;
import com.voltixclient.gui.Pagina;
import com.voltixclient.gui.componenti.Area;
import com.voltixclient.gui.componenti.CampoTesto;
import com.voltixclient.gui.componenti.Hover;
import com.voltixclient.gui.componenti.Icone;
import com.voltixclient.gui.componenti.ListaImpostazioni;
import com.voltixclient.gui.componenti.Suoni;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * La pagina "Mod": la griglia di card con tutti i moduli.
 *  - clic sinistro sulla card = accende/spegne il modulo
 *  - clic destro = apre le impostazioni nel pannello laterale
 *  - clic sul pallino in alto a destra = preferito
 */
public class PaginaMod extends Pagina {
	private static final String[] SCHEDE = {"tutte", "preferite", "hud", "visuali", "utilita"};
	private static final int COLONNE = 4;
	private static final int SPAZIO = 10;

	private final CampoTesto ricercaLaterale;
	private final CampoTesto filtro = new CampoTesto(Testi.t("voltix.mod.filtra"), "cerca");
	private final Hover hover = new Hover(150);
	private final ListaImpostazioni lista = new ListaImpostazioni();

	private int scheda = 0;
	private final Animazione sottolineaX = new Animazione(0, 200);
	private final Animazione sottolineaL = new Animazione(0, 200);
	private boolean sottolineaPronta = false;

	// Scorrimento fluido: 'obiettivo' è dove vogliamo arrivare, 'scorrimento' dove siamo.
	private double scorrimento = 0;
	private double obiettivo = 0;
	private double massimoScorrimento = 0;
	private long ultimoFrame = System.nanoTime();

	// Pannello delle impostazioni
	private Modulo moduloAperto = null;

	/** Il modulo con il pannello impostazioni aperto (null se chiuso). Per le prove con input veri. */
	public Modulo moduloAperto() {
		return pannello.obiettivo() > 0 ? moduloAperto : null;
	}
	private final Animazione pannello = new Animazione(0, 220);
	private double scorrimentoPannello = 0;
	private double massimoPannello = 0;
	private Area areaPannello = new Area(0, 0, 0, 0);
	private Area areaRipristina = new Area(0, 0, 0, 0);
	private Area areaChiudiPannello = new Area(0, 0, 0, 0);
	private Area areaInterruttore = new Area(0, 0, 0, 0);
	private final Hover hoverPannello = new Hover(160);

	// Zone cliccabili ricordate durante il disegno
	private final List<Object[]> zoneCard = new ArrayList<>();
	private final List<Object[]> zoneSchede = new ArrayList<>();
	private Area areaGriglia = new Area(0, 0, 0, 0);

	public PaginaMod(CampoTesto ricercaLaterale) {
		super("mod", "mod");
		this.ricercaLaterale = ricercaLaterale;
	}

	// ------------------------------------------------------------------
	// Quali moduli mostrare
	// ------------------------------------------------------------------

	private boolean nellaScheda(Modulo m, int s) {
		switch (SCHEDE[s]) {
			case "preferite":
				return m.preferito();
			case "hud":
				return m.categoria() == Categoria.HUD;
			case "visuali":
				return m.categoria() == Categoria.VISUALI;
			case "utilita":
				return m.categoria() == Categoria.UTILITA;
			default:
				return true;
		}
	}

	private static boolean corrisponde(Modulo m, String testo) {
		if (testo.isEmpty()) {
			return true;
		}
		String t = testo.toLowerCase(Locale.ROOT);
		return m.nome().toLowerCase(Locale.ROOT).contains(t) || m.descrizione().toLowerCase(Locale.ROOT).contains(t);
	}

	private List<Modulo> moduliVisibili() {
		List<Modulo> risultato = new ArrayList<>();
		for (Modulo m : VoltixClient.get().moduli.tutti()) {
			if (nellaScheda(m, scheda) && corrisponde(m, filtro.testo()) && corrisponde(m, ricercaLaterale.testo())) {
				risultato.add(m);
			}
		}
		return risultato;
	}

	private int conta(int s) {
		int n = 0;
		for (Modulo m : VoltixClient.get().moduli.tutti()) {
			if (nellaScheda(m, s)) {
				n++;
			}
		}
		return n;
	}

	// ------------------------------------------------------------------
	// Disegno
	// ------------------------------------------------------------------

	@Override
	public void disegna(RenderBackend r, double x, double y, double l, double a, double mx, double my) {
		// Se il pannello impostazioni è aperto, il mouse "non vede" le card sotto.
		boolean pannelloAperto = moduloAperto != null && pannello.obiettivo() > 0;
		double gmx = pannelloAperto && areaPannello.contiene(mx, my) ? -1000 : mx;

		// Titolo e conteggio
		titolo(r, nome(), x, y);
		int attivi = 0;
		for (Modulo m : VoltixClient.get().moduli.tutti()) {
			if (m.attivo()) {
				attivi++;
			}
		}
		r.testo(Testi.t("voltix.mod.conteggio", VoltixClient.get().moduli.tutti().size(), attivi), x, y + 21, Colori.GRIGIO, false);

		// Campo "Filtra mod" in alto a destra
		double lf = Math.min(170, l * 0.35);
		filtro.disegna(r, x + l - lf - 22, y + 2, lf, 20, gmx, my);

		// Schede con contatore e sottolineatura animata
		disegnaSchede(r, x, y + 38, gmx, my);

		// Griglia delle card
		double gy = y + 64;
		double ga = a - 64;
		areaGriglia = new Area(x, gy, l, ga);
		disegnaGriglia(r, x, gy, l, ga, gmx, my);

		// Pannello impostazioni laterale (scorre da destra)
		disegnaPannello(r, x, y, l, a, mx, my);
	}

	private void disegnaSchede(RenderBackend r, double x, double y, double mx, double my) {
		zoneSchede.clear();
		double tx = x;
		double xScelta = 0;
		double lScelta = 0;
		for (int i = 0; i < SCHEDE.length; i++) {
			String nome = Testi.t("voltix.scheda." + SCHEDE[i]);
			String numero = String.valueOf(conta(i));
			double ln = r.larghezzaTesto(nome);
			double lc = r.larghezzaTesto(numero) + 8;
			double larghezzaScheda = ln + 5 + lc;
			Area area = new Area(tx - 4, y - 4, larghezzaScheda + 8, 18);
			boolean scelta = i == scheda;
			double h = hover.valore("scheda" + i, scelta || area.contiene(mx, my));
			r.testo(nome, tx, y, Colori.mescola(Colori.GRIGIO, Colori.BIANCO, h), false);
			// il contatore in una "pillola"
			r.rettangoloArrotondato(tx + ln + 5, y - 1.5, lc, 11, 5.5,
				scelta ? Colori.conAlfa(Colori.accento(), 0.25) : 0xFF1A2438);
			r.testo(numero, tx + ln + 9, y, scelta ? Colori.accento() : Colori.GRIGIO, false);
			if (scelta) {
				xScelta = tx;
				lScelta = larghezzaScheda;
			}
			zoneSchede.add(new Object[]{area, i});
			tx += larghezzaScheda + 16;
		}
		if (!sottolineaPronta || !Hover.animazioniAttive()) {
			sottolineaX.imposta(xScelta);
			sottolineaL.imposta(lScelta);
			sottolineaPronta = true;
		} else {
			sottolineaX.vaiA(xScelta);
			sottolineaL.vaiA(lScelta);
		}
		r.rettangolo(x, y + 13, tx - x - 16, 1, 0xFF1A2438);
		r.alone(sottolineaX.valore(), y + 12, sottolineaL.valore(), 2, 1, 3, Colori.conAlfa(Colori.accento(), 0.35));
		r.rettangoloArrotondato(sottolineaX.valore(), y + 12, sottolineaL.valore(), 2, 1, Colori.accento());
	}

	private void disegnaGriglia(RenderBackend r, double x, double y, double l, double a, double mx, double my) {
		zoneCard.clear();
		List<Modulo> moduli = moduliVisibili();
		double lc = (l - 8 - SPAZIO * (COLONNE - 1)) / COLONNE; // 8 = spazio per la barra di scorrimento
		double ac = Math.max(84, Math.min(124, lc * 0.82));
		int righe = (moduli.size() + COLONNE - 1) / COLONNE;
		double altezzaTotale = righe * ac + Math.max(0, righe - 1) * SPAZIO + 6;
		massimoScorrimento = Math.max(0, altezzaTotale - a);
		aggiornaScorrimento();

		if (moduli.isEmpty()) {
			String vuoto = Testi.t("voltix.mod.nessuna");
			r.testo(vuoto, x + (l - r.larghezzaTesto(vuoto)) / 2, y + 40, Colori.GRIGIO, false);
			return;
		}

		// Disegniamo solo dentro l'area della griglia (un po' più alta per l'effetto "card che si alza").
		r.inizioRitaglio(x - 8, y - 2, l + 16, a + 2);
		for (int i = 0; i < moduli.size(); i++) {
			Modulo m = moduli.get(i);
			double cx = x + (i % COLONNE) * (lc + SPAZIO);
			double cy = y + 4 + (i / COLONNE) * (ac + SPAZIO) - scorrimento;
			if (cy + ac < y - 10 || cy > y + a + 10) {
				continue; // fuori dallo schermo: non serve disegnarla
			}
			disegnaCard(r, m, cx, cy, lc, ac, mx, my, y, a);
		}
		r.fineRitaglio();

		// Barra di scorrimento sottile
		if (massimoScorrimento > 0) {
			double altezzaBarra = Math.max(20, a * a / altezzaTotale);
			double yb = y + (a - altezzaBarra) * (scorrimento / massimoScorrimento);
			r.rettangoloArrotondato(x + l - 3, y, 3, a, 1.5, 0x18FFFFFF);
			r.rettangoloArrotondato(x + l - 3, yb, 3, altezzaBarra, 1.5, Colori.conAlfa(Colori.accento(), 0.6));
		}
	}

	private void disegnaCard(RenderBackend r, Modulo m, double cx, double cy, double lc, double ac,
	                         double mx, double my, double yGriglia, double aGriglia) {
		boolean visibileMouse = my >= yGriglia && my < yGriglia + aGriglia;
		boolean sopra = visibileMouse && Area.dentro(mx, my, cx, cy, lc, ac);
		double h = hover.valore(m, sopra);
		double y0 = cy - 2 * h; // all'hover la card si alza di 2 pixel

		if (h > 0.01) {
			r.alone(cx, y0, lc, ac, 9, 7, Colori.conAlfa(Colori.accento(), 0.16 * h));
		}
		r.rettangoloArrotondato(cx, y0, lc, ac, 9, Colori.mescola(Colori.CARD, 0xFF18233A, h));
		r.bordoArrotondato(cx, y0, lc, ac, 9, 1, Colori.conAlfa(Colori.accento(), 0.10 + 0.45 * h));

		// Icona
		int coloreIcona = m.attivo() ? Colori.accento() : Colori.mescola(Colori.GRIGIO, Colori.GRIGIO_CHIARO, h);
		double dimIcona = Math.min(26, ac * 0.26);
		if (m.attivo()) {
			r.alone(cx + lc / 2 - dimIcona / 2, y0 + 14, dimIcona, dimIcona, dimIcona / 2, 6, Colori.conAlfa(Colori.accento(), 0.10));
		}
		Icone.disegna(r, m.icona(), cx + lc / 2, y0 + 14 + dimIcona / 2, dimIcona, coloreIcona);

		// Descrizione (piccola, una riga). Se il server blocca il modulo lo diciamo qui.
		String desc = r.accorcia(m.bloccato() ? Testi.t("voltix.mod.bloccata") : m.descrizione(), (int) (lc - 14));
		double ld = r.larghezzaTesto(desc);
		r.testo(desc, cx + (lc - ld) / 2, y0 + ac - 42, m.bloccato() ? 0xFFE0A050 : Colori.GRIGIO, false);
		if (m.bloccato()) {
			// lucchetto in alto a sinistra
			Icone.disegna(r, "lucchetto", cx + 12, y0 + 12, 10, 0xFFE0A050);
		}

		// Pallino "preferito" in alto a destra
		Area areaPreferito = new Area(cx + lc - 18, y0 + 4, 14, 14);
		double hp = hover.valore("pref" + m.id(), visibileMouse && areaPreferito.contiene(mx, my));
		if (m.preferito()) {
			r.alone(cx + lc - 14.5, y0 + 7.5, 7, 7, 3.5, 2.5, Colori.conAlfa(Colori.accento(), 0.4));
			r.cerchio(cx + lc - 11, y0 + 11, 3.5, Colori.accento());
		} else {
			r.bordoArrotondato(cx + lc - 14.5, y0 + 7.5, 7, 7, 3.5, 1, Colori.mescola(0xFF3A4660, Colori.GRIGIO_CHIARO, hp));
		}

		// Pulsante largo con il nome: azzurro pieno se attivo, grigio scuro se spento
		double bx = cx + 7;
		double by = y0 + ac - 26;
		double bl = lc - 14;
		double t = hover.valore("attivo" + m.id(), m.attivo());
		// Bloccato: pulsante grigio (non si può accendere su questo server)
		int colorePulsante = m.bloccato() ? 0xFF2A3142 : Colori.mescola(0xFF1E2840, Colori.accento(), t);
		r.rettangoloArrotondato(bx, by, bl, 19, 6, colorePulsante);
		String nome = r.accorcia(m.nome(), (int) bl - 8);
		r.testo(nome, bx + (bl - r.larghezzaTesto(nome)) / 2, by + 5.5,
			Colori.mescola(Colori.GRIGIO_CHIARO, Colori.BLU_NOTTE, t), false);

		zoneCard.add(new Object[]{new Area(cx, cy, lc, ac), m, areaPreferito});
		if (cy >= areaGriglia.y && cy + ac <= areaGriglia.y + areaGriglia.a) {
			com.voltixclient.sviluppo.Osservatore.bersaglio("card:" + m.id(), new Area(cx, cy, lc, ac));
		}
	}

	/** Scorrimento morbido: ci avviciniamo all'obiettivo un po' alla volta (basato sul tempo). */
	private void aggiornaScorrimento() {
		long ora = System.nanoTime();
		double secondi = Math.min(0.1, (ora - ultimoFrame) / 1_000_000_000.0);
		ultimoFrame = ora;
		obiettivo = Math.max(0, Math.min(massimoScorrimento, obiettivo));
		boolean fluido = VoltixClient.get().opzioni.preferenze.scorrimentoFluido.attiva();
		if (fluido) {
			scorrimento += (obiettivo - scorrimento) * Math.min(1, secondi * 14);
		} else {
			scorrimento = obiettivo;
		}
	}

	// ------------------------------------------------------------------
	// Pannello impostazioni laterale
	// ------------------------------------------------------------------

	private void disegnaPannello(RenderBackend r, double x, double y, double l, double a, double mx, double my) {
		if (moduloAperto == null) {
			return;
		}
		double v = pannello.valore();
		if (v <= 0.001 && pannello.obiettivo() == 0) {
			moduloAperto = null;
			return;
		}
		double lp = Math.min(270, l * 0.5);
		double px = x + l - lp * v + 8 * (1 - v);
		double py = y - 4;
		double pa = a + 8;
		areaPannello = new Area(px, py, lp, pa);

		// ombra a sinistra del pannello
		r.gradienteOrizzontale(px - 24, py, 24, pa, 0x00000000, Colori.conAlfa(0xFF000000, 0.35 * v));
		r.rettangoloArrotondato(px, py, lp + 10, pa, 10, 0xF20E1626);
		r.bordoArrotondato(px, py, lp + 10, pa, 10, 1, Colori.conAlfa(Colori.accento(), 0.25));

		Modulo m = moduloAperto;
		double ix = px + 14;
		double il = lp - 28;
		// Intestazione: icona, nome, descrizione, X
		Icone.disegna(r, m.icona(), ix + 8, py + 22, 16, Colori.accento());
		r.testoScalato("§l" + m.nome(), ix + 22, py + 15, 1.25, Colori.BIANCO, false);
		areaChiudiPannello = new Area(px + lp - 22, py + 10, 16, 16);
		com.voltixclient.sviluppo.Osservatore.bersaglio("pannello:chiudi", areaChiudiPannello);
		double hx = hoverPannello.valore("x", areaChiudiPannello.contiene(mx, my));
		Icone.disegna(r, "x", px + lp - 14, py + 18, 9, Colori.mescola(Colori.GRIGIO, Colori.BIANCO, hx));
		double yd = py + 36;
		for (String riga : aCapo(r, m.descrizione(), (int) il)) {
			r.testo(riga, ix, yd, Colori.GRIGIO, false);
			yd += 10;
		}

		// Interruttore "Attivo"
		yd += 6;
		areaInterruttore = new Area(ix - 4, yd, il + 8, 20);
		com.voltixclient.sviluppo.Osservatore.bersaglio("pannello:interruttore", areaInterruttore);
		r.rettangoloArrotondato(ix - 4, yd, il + 8, 20, 6, 0xFF141E33);
		r.testo(m.bloccato() ? Testi.t("voltix.mod.bloccata") : Testi.t("voltix.mod.attivo"), ix + 2, yd + 6,
			m.bloccato() ? 0xFFE0A050 : Colori.BIANCO, false);
		ListaImpostazioni.disegnaInterruttore(r, hoverPannello, m, m.attivo(), ix + il - 24, yd + 4.5);
		yd += 28;
		r.rettangolo(ix, yd - 4, il, 1, 0x14FFFFFF);

		// Le impostazioni del modulo, con scorrimento se sono tante
		double yLista = yd;
		double aLista = py + pa - 34 - yLista;
		r.inizioRitaglio(px, yLista - 2, lp, aLista + 2);
		double altezzaLista;
		if (m.impostazioni().isEmpty()) {
			r.testo(Testi.t("voltix.mod.nessuna_impostazione"), ix, yLista + 4, Colori.GRIGIO, false);
			altezzaLista = 20;
		} else {
			altezzaLista = lista.disegna(r, m, ix, yLista - scorrimentoPannello, il, mx, my);
		}
		r.fineRitaglio();
		massimoPannello = Math.max(0, altezzaLista - aLista);
		scorrimentoPannello = Math.max(0, Math.min(massimoPannello, scorrimentoPannello));

		// Pulsante "Ripristina"
		areaRipristina = new Area(ix, py + pa - 28, il, 18);
		double hr = hoverPannello.valore("ripristina", areaRipristina.contiene(mx, my));
		r.rettangoloArrotondato(areaRipristina.x, areaRipristina.y, areaRipristina.l, areaRipristina.a, 6,
			Colori.mescola(0xFF1A2438, 0xFF24314C, hr));
		String testo = Testi.t("voltix.mod.ripristina");
		r.testo(testo, ix + (il - r.larghezzaTesto(testo)) / 2, areaRipristina.y + 5, Colori.GRIGIO_CHIARO, false);
	}

	/** Divide un testo in righe che stanno nella larghezza data. */
	static List<String> aCapo(RenderBackend r, String testo, int larghezza) {
		List<String> righe = new ArrayList<>();
		StringBuilder riga = new StringBuilder();
		for (String parola : testo.split(" ")) {
			String prova = riga.length() == 0 ? parola : riga + " " + parola;
			if (r.larghezzaTesto(prova) > larghezza && riga.length() > 0) {
				righe.add(riga.toString());
				riga = new StringBuilder(parola);
			} else {
				riga = new StringBuilder(prova);
			}
		}
		if (riga.length() > 0) {
			righe.add(riga.toString());
		}
		return righe;
	}

	/** Apre il pannello delle impostazioni di un modulo. */
	public void apriPannello(Modulo m) {
		if (moduloAperto != m) {
			lista.chiudiTutto();
			scorrimentoPannello = 0;
		}
		moduloAperto = m;
		if (!Hover.animazioniAttive()) {
			pannello.imposta(1);
		}
		pannello.vaiA(1);
	}

	private void chiudiPannello() {
		lista.chiudiTutto();
		if (!Hover.animazioniAttive()) {
			pannello.imposta(0);
		}
		pannello.vaiA(0);
	}

	// ------------------------------------------------------------------
	// Mouse e tastiera
	// ------------------------------------------------------------------

	@Override
	public void aperta() {
		sottolineaPronta = false;
	}

	@Override
	public boolean cliccato(double mx, double my, int pulsante) {
		// 1. Il pannello delle impostazioni ha la precedenza.
		if (moduloAperto != null && pannello.obiettivo() > 0) {
			if (areaPannello.contiene(mx, my)) {
				if (areaChiudiPannello.contiene(mx, my)) {
					Suoni.clic();
					chiudiPannello();
				} else if (areaInterruttore.contiene(mx, my)) {
					Suoni.clic();
					moduloAperto.inverti();
				} else if (areaRipristina.contiene(mx, my)) {
					Suoni.clic();
					moduloAperto.ripristinaTutto();
					lista.chiudiTutto();
				} else {
					lista.cliccato(mx, my, pulsante);
				}
				return true;
			}
			chiudiPannello(); // clic fuori dal pannello: lo chiudiamo
		}

		// 2. Campo filtro e schede
		filtro.cliccato(mx, my);
		for (Object[] zona : zoneSchede) {
			if (((Area) zona[0]).contiene(mx, my)) {
				scheda = (Integer) zona[1];
				obiettivo = 0;
				Suoni.clic();
				return true;
			}
		}

		// 3. Le card
		if (!areaGriglia.contiene(mx, my)) {
			return false;
		}
		for (Object[] zona : zoneCard) {
			Modulo m = (Modulo) zona[1];
			if (pulsante == 0 && ((Area) zona[2]).contiene(mx, my)) {
				m.impostaPreferito(!m.preferito());
				Suoni.clic();
				return true;
			}
			if (((Area) zona[0]).contiene(mx, my)) {
				Suoni.clic();
				if (pulsante == 0) {
					m.inverti();
				} else if (pulsante == 1) {
					apriPannello(m);
				}
				return true;
			}
		}
		return false;
	}

	@Override
	public void rotellina(double mx, double my, int direzione) {
		if (moduloAperto != null && pannello.obiettivo() > 0 && areaPannello.contiene(mx, my)) {
			scorrimentoPannello = Math.max(0, Math.min(massimoPannello, scorrimentoPannello - direzione * 24));
			return;
		}
		obiettivo -= direzione * 40;
	}

	@Override
	public boolean tasto(char carattere, int codice) {
		if (filtro.tasto(carattere, codice)) {
			obiettivo = 0;
			return true;
		}
		if (codice == 1 && moduloAperto != null && pannello.obiettivo() > 0) {
			chiudiPannello(); // Esc chiude prima il pannello, poi il menu
			return true;
		}
		return false;
	}
}
