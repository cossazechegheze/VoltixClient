package com.voltixclient.gui;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.Testi;
import com.voltixclient.core.anim.Animazione;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.render.RenderBackend;
import com.voltixclient.gui.componenti.Area;
import com.voltixclient.gui.componenti.CampoTesto;
import com.voltixclient.gui.componenti.Hover;
import com.voltixclient.gui.componenti.Icone;
import com.voltixclient.gui.componenti.Suoni;
import com.voltixclient.gui.componenti.TestaGiocatore;
import com.voltixclient.gui.pagine.PaginaImpostazioni;
import com.voltixclient.gui.pagine.PaginaMod;
import com.voltixclient.gui.pagine.PaginaProfili;
import com.voltixclient.gui.pagine.PaginaTasti;
import com.voltixclient.gui.pagine.PaginaTemi;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Il menu di VoltixClient (ClickGUI), che si apre con Shift destro.
 *
 *  +------------+--------------------------------------+
 *  | LOGO       |  Pagina scelta (Mod, Profili, ...)   |
 *  | Cerca...   |                                      |
 *  | sezioni    |                                      |
 *  | [Mod. HUD] |                                      |
 *  | giocatore  |                                      |
 *  +------------+--------------------------------------+
 */
public class ClickGuiScreen extends SchermataVoltix {
	/** Durata dell'animazione di apertura e chiusura, in millisecondi. */
	private static final int DURATA_APERTURA = 180;
	/** La pagina aperta l'ultima volta, così riapriamo il menu dove eravamo. */
	private static String ultimaPagina = "mod";

	private final Screen precedente;
	private final Animazione apertura = new Animazione(0, DURATA_APERTURA);
	private boolean chiusura = false;

	/** Sezioni della barra laterale: titolo -> pagine. */
	private final Map<String, List<Pagina>> sezioni = new LinkedHashMap<>();
	private final PaginaMod paginaMod;
	private Pagina attuale;

	/** Per le prove con input veri: la pagina aperta e il pannello del modulo aperto. */
	public String descrizioneProva() {
		com.voltixclient.core.modulo.Modulo m = paginaMod.moduloAperto();
		return "pagina=" + attuale.id() + " pannello=" + (m == null ? "-" : m.id());
	}

	private final CampoTesto cerca = new CampoTesto(Testi.t("voltix.menu.cerca"), "cerca");
	private final Hover hover = new Hover(140);
	private final Animazione barraY = new Animazione(0, 160);
	private boolean primaVolta = true;

	// Le zone cliccabili, ricordate durante il disegno.
	private final List<Object[]> zoneLaterali = new ArrayList<>();
	private Area pannello = new Area(0, 0, 0, 0);
	private Area pulsanteHud = new Area(0, 0, 0, 0);
	private Area pulsanteChiudi = new Area(0, 0, 0, 0);

	public ClickGuiScreen(Screen precedente) {
		this.precedente = precedente;
		VoltixClient v = VoltixClient.get();
		paginaMod = new PaginaMod(cerca);
		aggiungiSezione("voltix.sezione.mod", paginaMod, new PaginaProfili(), new PaginaTasti());
		aggiungiSezione("voltix.sezione.voltix",
			new PaginaImpostazioni("generale", "generale", v.opzioni.generale),
			new PaginaImpostazioni("menu_principale", "menu", v.opzioni.menuPrincipale));
		aggiungiSezione("voltix.sezione.personalizzazione",
			new PaginaTemi(),
			new com.voltixclient.gui.pagine.PaginaMirino(),
			new PaginaImpostazioni("preferenze", "preferenze", v.opzioni.preferenze));
		attuale = trovaPagina(ultimaPagina);
		attuale.aperta();
	}

	private void aggiungiSezione(String titolo, Pagina... pagine) {
		List<Pagina> lista = new ArrayList<>();
		for (Pagina p : pagine) {
			lista.add(p);
		}
		sezioni.put(titolo, lista);
	}

	private Pagina trovaPagina(String id) {
		for (List<Pagina> lista : sezioni.values()) {
			for (Pagina p : lista) {
				if (p.id().equals(id)) {
					return p;
				}
			}
		}
		return paginaMod;
	}

	private void apriPagina(Pagina p) {
		if (p != attuale) {
			attuale = p;
			ultimaPagina = p.id();
			p.aperta();
			Suoni.clic();
		}
	}

	@Override
	public void init() {
		// Chiamato anche quando si torna dall'editor dell'HUD: ripartiamo con l'animazione.
		chiusura = false;
		apertura.imposta(Hover.animazioniAttive() ? 0 : 1);
		apertura.vaiA(1);
	}

	/** Chiude il menu con l'animazione inversa. */
	private void chiudi() {
		if (!chiusura) {
			chiusura = true;
			apertura.vaiA(0);
			VoltixClient.get().config.salva();
		}
	}

	@Override
	public void removed() {
		VoltixClient.get().config.salva();
	}

	// ------------------------------------------------------------------
	// Disegno
	// ------------------------------------------------------------------

	@Override
	protected void primaDelDisegno(int mouseX, int mouseY, float delta) {
		// Nel menu principale del gioco disegniamo dietro la schermata precedente.
		if (precedente != null && client.world == null) {
			precedente.render(-100, -100, delta);
		}
	}

	@Override
	protected void disegna(RenderBackend r, double mx, double my, float delta) {
		if (chiusura && (apertura.finita() || !Hover.animazioniAttive())) {
			client.setScreen(precedente);
			return;
		}
		// Il colore del tema può cambiare dalle impostazioni: lo applichiamo subito.
		Colori.impostaAccento(VoltixClient.get().opzioni.tema.accento.colore());
		double v = apertura.valore();

		// 1. Il gioco dietro, scurito con una sfumatura (sulla 1.8.9 non c'è la sfocatura).
		double scuro = VoltixClient.get().opzioni.preferenze.oscuraSfondo.valore() / 100.0;
		r.gradienteVerticale(0, 0, larghezza, altezza,
			Colori.conAlfa(Colori.BLU_NOTTE, scuro * 0.7 * v), Colori.conAlfa(0xFF03060D, scuro * v));

		// 2. Il pannello, che appare con dissolvenza e zoom da 95% a 100%.
		double pl = Math.round(larghezza * 0.75);
		double pa = Math.round(altezza * 0.80);
		double px = Math.round((larghezza - pl) / 2);
		double py = Math.round((altezza - pa) / 2);
		pannello = new Area(px, py, pl, pa);

		r.salva();
		double zoom = 0.95 + 0.05 * v;
		r.sposta(larghezza / 2.0, altezza / 2.0);
		r.scala(zoom);
		r.sposta(-larghezza / 2.0, -altezza / 2.0);
		r.impostaAlfaGlobale(v);

		r.alone(px, py, pl, pa, 11, 10, Colori.conAlfa(Colori.accento(), 0.06));
		r.rettangoloArrotondato(px, py, pl, pa, 11, Colori.conAlfa(Colori.BLU_NOTTE, 0.85));
		r.bordoArrotondato(px, py, pl, pa, 11, 1, Colori.conAlfa(Colori.accento(), 0.22));

		double lb = Math.max(150, Math.min(220, Math.round(pl * 0.24)));
		disegnaBarraLaterale(r, px, py, lb, pa, mx, my);

		// 3. La pagina scelta, a destra.
		double cx = px + lb + 16;
		double cy = py + 16;
		attuale.disegna(r, cx, cy, pl - lb - 32, pa - 32, mx, my);

		// 4. Il pulsante X per chiudere.
		pulsanteChiudi = new Area(px + pl - 24, py + 8, 16, 16);
		double hx = hover.valore("chiudi", pulsanteChiudi.contiene(mx, my));
		if (hx > 0.01) {
			r.cerchio(px + pl - 16, py + 16, 9, Colori.conAlfa(Colori.BIANCO, 0.08 * hx));
		}
		Icone.disegna(r, "x", px + pl - 16, py + 16, 10, Colori.mescola(Colori.GRIGIO, Colori.BIANCO, hx));

		r.impostaAlfaGlobale(1);
		r.ripristina();
	}

	private void disegnaBarraLaterale(RenderBackend r, double px, double py, double lb, double pa, double mx, double my) {
		zoneLaterali.clear();
		r.rettangoloArrotondato(px + 6, py + 6, lb - 6, pa - 12, 9, 0x70050912);

		// Logo con alone azzurro che "respira" lentamente.
		double lx = px + 16;
		double ly = py + 16;
		double respiro = (Math.sin(System.nanoTime() / 1_000_000_000.0 * 2.0) + 1) / 2; // da 0 a 1
		r.alone(lx + 3, ly + 3, 26, 26, 13, 5 + 3 * respiro, Colori.conAlfa(Colori.accento(), 0.20 + 0.20 * respiro));
		r.immagine(VoltixClient.ICONA, lx, ly, 32, 32, Colori.BIANCO);
		r.testo("§lVOLTIXCLIENT", lx + 38, ly + 7, Colori.accento(), false);
		r.testo("v" + VoltixClient.VERSIONE, lx + 38, ly + 19, Colori.GRIGIO, false);

		// Barra di ricerca (Ctrl+K)
		cerca.disegna(r, px + 14, py + 58, lb - 22, 18, mx, my);
		if (!cerca.attivo() && cerca.testo().isEmpty()) {
			r.testo("Ctrl+K", px + lb - 12 - r.larghezzaTesto("Ctrl+K"), py + 63, 0xFF3A4660, false);
		}

		// Sezioni e voci
		double y = py + 88;
		double yAttuale = -1;
		for (Map.Entry<String, List<Pagina>> sezione : sezioni.entrySet()) {
			r.testo(Testi.t(sezione.getKey()), px + 16, y, 0xFF56627A, false);
			y += 12;
			for (Pagina p : sezione.getValue()) {
				Area area = new Area(px + 12, y, lb - 18, 18);
				com.voltixclient.sviluppo.Osservatore.bersaglio("pagina:" + p.id(), area);
				boolean scelta = p == attuale;
				double h = hover.valore(p, area.contiene(mx, my) || scelta);
				if (h > 0.01) {
					r.rettangoloArrotondato(area.x, area.y, area.l, area.a, 5,
						Colori.conAlfa(scelta ? Colori.accento() : Colori.BIANCO, (scelta ? 0.12 : 0.05) * h));
				}
				int colore = scelta ? Colori.BIANCO : Colori.mescola(Colori.GRIGIO_CHIARO, Colori.BIANCO, h);
				Icone.disegna(r, p.icona(), area.x + 12, area.y + 9, 10, scelta ? Colori.accento() : colore);
				r.testo(r.accorcia(p.nome(), (int) area.l - 30), area.x + 24, area.y + 5, colore, false);
				if (scelta) {
					yAttuale = area.y + 3;
				}
				zoneLaterali.add(new Object[]{area, p});
				y += 20;
			}
			y += 6;
		}

		// La barretta azzurra che scorre fino alla voce scelta.
		if (yAttuale >= 0) {
			if (primaVolta || !Hover.animazioniAttive()) {
				barraY.imposta(yAttuale);
				primaVolta = false;
			} else {
				barraY.vaiA(yAttuale);
			}
			double by = barraY.valore();
			r.alone(px + 9, by, 2, 12, 1, 3, Colori.conAlfa(Colori.accento(), 0.4));
			r.rettangoloArrotondato(px + 9, by, 2, 12, 1, Colori.accento());
		}

		// In basso: scheda del giocatore e, sopra, il pulsante "Modifica HUD".
		double sy = py + pa - 50;
		r.rettangoloArrotondato(px + 12, sy, lb - 18, 36, 7, 0x60101828);
		TestaGiocatore.disegna(r, px + 19, sy + 7, 22);
		r.testo(r.accorcia(TestaGiocatore.nome(), (int) lb - 60), px + 47, sy + 8, Colori.BIANCO, false);
		r.testo(r.accorcia("Legacy Fabric 1.8.9", (int) lb - 60), px + 47, sy + 20, Colori.GRIGIO, false);

		pulsanteHud = new Area(px + 12, sy - 26, lb - 18, 20);
		com.voltixclient.sviluppo.Osservatore.bersaglio("menu:modifica_hud", pulsanteHud);
		double hh = hover.valore("hud", pulsanteHud.contiene(mx, my));
		r.rettangoloArrotondato(pulsanteHud.x, pulsanteHud.y, pulsanteHud.l, pulsanteHud.a, 6,
			Colori.mescola(Colori.conAlfa(Colori.accento(), 0.12), Colori.accento(), hh));
		if (hh > 0.01) {
			r.alone(pulsanteHud.x, pulsanteHud.y, pulsanteHud.l, pulsanteHud.a, 6, 4, Colori.conAlfa(Colori.accento(), 0.3 * hh));
		}
		String testoHud = Testi.t("voltix.menu.modifica_hud");
		int cTesto = Colori.mescola(Colori.accento(), Colori.BLU_NOTTE, hh);
		double larghezzaTesto = r.larghezzaTesto(testoHud) + 14;
		double tx = pulsanteHud.x + (pulsanteHud.l - larghezzaTesto) / 2;
		Icone.disegna(r, "hud", tx + 4, pulsanteHud.y + 10, 9, cTesto);
		r.testo(testoHud, tx + 14, pulsanteHud.y + 6, cTesto, false);
	}

	// ------------------------------------------------------------------
	// Mouse e tastiera
	// ------------------------------------------------------------------

	@Override
	protected void cliccato(double mx, double my, int pulsante) {
		if (chiusura) {
			return;
		}
		boolean eraAttivo = cerca.attivo();
		if (cerca.cliccato(mx, my)) {
			apriPagina(paginaMod);
			return;
		}
		if (eraAttivo && cerca.testo().isEmpty()) {
			cerca.impostaAttivo(false);
		}
		if (pulsanteChiudi.contiene(mx, my)) {
			Suoni.clic();
			chiudi();
			return;
		}
		if (!pannello.contiene(mx, my)) {
			chiudi(); // clic fuori dal pannello
			return;
		}
		for (Object[] zona : zoneLaterali) {
			if (((Area) zona[0]).contiene(mx, my)) {
				apriPagina((Pagina) zona[1]);
				return;
			}
		}
		if (pulsanteHud.contiene(mx, my)) {
			Suoni.clic();
			client.setScreen(new HudEditorScreen(this));
			return;
		}
		attuale.cliccato(mx, my, pulsante);
	}

	@Override
	protected void rilasciato(double mx, double my, int pulsante) {
		attuale.rilasciato(mx, my, pulsante);
	}

	@Override
	protected void rotellina(double mx, double my, int direzione) {
		attuale.rotellina(mx, my, direzione);
	}

	@Override
	protected void tasto(char carattere, int codice) {
		boolean ctrl = Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL);
		if (ctrl && codice == Keyboard.KEY_K) {
			cerca.impostaAttivo(true); // Ctrl+K: vai alla ricerca
			apriPagina(paginaMod);
			return;
		}
		if (cerca.tasto(carattere, codice)) {
			if (attuale != paginaMod) {
				apriPagina(paginaMod);
			}
			return;
		}
		if (attuale.tasto(carattere, codice)) {
			return;
		}
		if (codice == Keyboard.KEY_ESCAPE || codice == VoltixClient.get().tasti.menu) {
			chiudi();
		}
	}

	/** Solo per la prova automatica: apre una pagina o il pannello di un modulo. */
	public void prova(String pagina, String modulo) {
		apriPagina(trovaPagina(pagina));
		if (modulo != null) {
			paginaMod.apriPannello(VoltixClient.get().moduli.trova(modulo));
		}
	}
}
