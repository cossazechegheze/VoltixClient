package com.voltixclient.gui;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.Testi;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.render.RenderBackend;
import com.voltixclient.gui.componenti.Hover;
import com.voltixclient.gui.componenti.Suoni;
import com.voltixclient.gui.componenti.TestaGiocatore;
import com.voltixclient.render.FontVoltix;
import net.minecraft.client.gui.screen.SettingsScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import org.lwjgl.Sys;

import java.io.File;

/**
 * Il menu principale di VoltixClient (sostituisce quello di Minecraft).
 *
 *  - sfondo a tutto schermo, ritagliato al centro senza mai stirarlo;
 *  - logo al centro con un alone azzurro che "respira";
 *  - pulsanti Singleplayer e Multiplayer azzurri e arrotondati;
 *  - in alto a sinistra: il tuo account (testa + nome) con il menu "Cambia account"
 *    e un pulsante che apre la pagina del progetto;
 *  - in alto a destra: il logo (apre le Opzioni di Minecraft) e la X (esce).
 */
public class VoltixMenuScreen extends SchermataVoltix {
	public static final String PAGINA_PROGETTO = "https://github.com/cossazechegheze/VoltixClient";

	private static final String SFONDO_16x9 = "voltixclient:textures/menu/sfondo_16x9.png";
	private static final String SFONDO_ALTO = "voltixclient:textures/menu/sfondo_alto.png";
	private static final String ALONE = "voltixclient:textures/menu/alone_logo.png";
	private static final String ICONA_PERSONA = "voltixclient:textures/menu/persona.png";
	private static final String ICONA_PERSONE = "voltixclient:textures/menu/persone.png";
	private static final String ICONA_LINK = "voltixclient:textures/menu/link.png";
	private static final String ICONA_FRECCIA = "voltixclient:textures/menu/freccia_giu.png";
	private static final String ICONA_CHIUDI = "voltixclient:textures/menu/chiudi.png";
	/** Il logo con l'interno dell'esagono scuro, come nel riferimento. */
	private static final String LOGO = "voltixclient:textures/menu/logo_menu.png";
	/** Il menu è disegnato in uno spazio alto 540 unità e poi ingrandito: stesse proporzioni su ogni schermo. */
	private static final double ALTEZZA_VIRTUALE = 540;

	private static final int AZZURRO = 0xFF1C9BEF;
	private static final int AZZURRO_CHIARO = 0xFF47B3F5;
	private static final int VETRO = 0xB30B1120;

	private final Hover hover = new Hover(140);
	private final long apertura = System.currentTimeMillis();
	private boolean tendinaAperta = false;
	private String avviso = null;
	private long avvisoFino = 0;

	// Posizioni calcolate a ogni frame (servono anche per i click).
	private double bx, by1, by2, bl, ba;
	private double accX, accY, accL, accA;
	private double linkX;
	private double logoBtnX, chiudiX, topY, topLato;
	private double tendX, tendY, tendL, tendA;

	/** Passa allo spazio "virtuale" alto 540: restituisce il fattore di ingrandimento. */
	private double virtuale() {
		double f = altezza / ALTEZZA_VIRTUALE;
		larghezza = (int) Math.round(larghezza / f);
		altezza = (int) ALTEZZA_VIRTUALE;
		return f;
	}

	private void calcola() {
		bl = 166;
		ba = 27;
		bx = larghezza / 2.0 - bl / 2;
		by1 = altezza * 0.465;
		by2 = by1 + ba + 6;
		accX = 14;
		accY = 9;
		accL = 112;
		accA = 21;
		linkX = accX + accL + 5;
		topLato = 23;
		topY = 9;
		chiudiX = larghezza - 14 - topLato;
		logoBtnX = chiudiX - 5 - topLato;
		tendX = accX;
		tendY = accY + accA + 4;
		tendL = accL;
		tendA = 22;
	}

	private static boolean dentro(double mx, double my, double x, double y, double l, double a) {
		return mx >= x && mx < x + l && my >= y && my < y + a;
	}

	@Override
	protected void disegna(RenderBackend r, double mxReale, double myReale, float delta) {
		double f = virtuale();
		double mx = mxReale / f;
		double my = myReale / f;
		r.salva();
		r.scala(f);
		calcola();
		disegnaSfondo(r);

		// Ingresso morbido: tutto appare in 0,4 secondi.
		double t = Math.min(1, (System.currentTimeMillis() - apertura) / 400.0);
		double ingresso = 1 - Math.pow(1 - t, 3);
		r.impostaAlfaGlobale(ingresso);

		disegnaLogo(r, ingresso);
		pulsante(r, "sp", Testi.t("voltix.menu.singleplayer"), ICONA_PERSONA, bx, by1, mx, my);
		pulsante(r, "mp", Testi.t("voltix.menu.multiplayer"), ICONA_PERSONE, bx, by2, mx, my);
		disegnaAccount(r, mx, my);
		disegnaInAlto(r, mx, my);
		if (avviso != null && System.currentTimeMillis() < avvisoFino) {
			double w = r.larghezzaTesto(avviso) + 16;
			r.rettangoloArrotondato(larghezza / 2.0 - w / 2, altezza - 34, w, 18, 6, VETRO);
			r.testo(avviso, larghezza / 2.0 - r.larghezzaTesto(avviso) / 2.0, altezza - 29, Colori.BIANCO, false);
		}
		r.impostaAlfaGlobale(1);
		r.ripristina();
		// Solo per le prove con input veri: dove sono i pulsanti.
		com.voltixclient.sviluppo.Osservatore.bersaglio("menu:giocatore_singolo", bx * f, by1 * f, bl * f, ba * f, pixelPerUnita);
		com.voltixclient.sviluppo.Osservatore.bersaglio("menu:multigiocatore", bx * f, by2 * f, bl * f, ba * f, pixelPerUnita);
		com.voltixclient.sviluppo.Osservatore.bersaglio("menu:opzioni", logoBtnX * f, topY * f, topLato * f, topLato * f, pixelPerUnita);
		com.voltixclient.sviluppo.Osservatore.bersaglio("menu:chiudi", chiudiX * f, topY * f, topLato * f, topLato * f, pixelPerUnita);
		com.voltixclient.sviluppo.Osservatore.bersaglio("menu:account", accX * f, accY * f, accL * f, accA * f, pixelPerUnita);
	}

	/** Sfondo "a copertura": riempie lo schermo, taglia i bordi in eccesso, mai stirato. */
	private void disegnaSfondo(RenderBackend r) {
		double rapportoSchermo = larghezza / (double) altezza;
		boolean alto = rapportoSchermo < 16 / 9.0 - 0.01;
		String img = alto ? SFONDO_ALTO : SFONDO_16x9;
		double il = 1920;
		double ia = alto ? 1280 : 1080;
		double u = 0, v = 0, lu = il, av = ia;
		if (rapportoSchermo > il / ia) {
			av = il / rapportoSchermo; // schermo più largo: tagliamo sopra e sotto
			v = (ia - av) / 2;
		} else {
			lu = ia * rapportoSchermo; // schermo più stretto: tagliamo ai lati
			u = (il - lu) / 2;
		}
		r.immagineParziale(img, 0, 0, larghezza, altezza, u, v, lu, av, il, ia, Colori.BIANCO);
	}

	private void disegnaLogo(RenderBackend r, double ingresso) {
		double lato = 70;
		double cx = larghezza / 2.0;
		double cy = by1 - 14 - lato / 2;
		// L'alone pulsa piano (2,5 secondi per un "respiro").
		double respiro = 0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 2500.0 * Math.PI * 2);
		double aloneLato = lato * 1.9;
		int alfaAlone = (int) (150 + 70 * respiro);
		if (VoltixClient.get().opzioni.menuPrincipale.aloneLogo.attiva()) {
			r.immagine(ALONE, cx - aloneLato / 2, cy - aloneLato / 2, aloneLato, aloneLato, Colori.conAlfa(Colori.BIANCO, alfaAlone / 255.0));
		}
		double s = lato * (0.92 + 0.08 * ingresso);
		r.immagine(LOGO, cx - s / 2, cy - s / 2, s, s, Colori.BIANCO);
	}

	private void pulsante(RenderBackend r, String id, String testo, String icona, double x, double y, double mx, double my) {
		double h = hover.valore(id, dentro(mx, my, x, y, bl, ba) && !tendinaAperta);
		double crescita = 2 * h;
		double px = x - crescita;
		double py = y - crescita / 2;
		double pl = bl + crescita * 2;
		double pa = ba + crescita;
		if (h > 0.01) {
			r.alone(px, py, pl, pa, 7, 8, Colori.conAlfa(AZZURRO_CHIARO, 0.45 * h));
		}
		int colore = Colori.mescola(AZZURRO, AZZURRO_CHIARO, h);
		r.rettangoloArrotondato(px, py, pl, pa, 6, Colori.conAlfa(colore, 0.94));
		// Riflesso leggero nella metà alta, come un vetro.
		r.gradienteVerticale(px + 2, py + 1, pl - 4, pa / 2, Colori.conAlfa(Colori.BIANCO, 0.14), Colori.conAlfa(Colori.BIANCO, 0.0));
		FontVoltix f = FontVoltix.get();
		double alt = 15;
		double icona_ = 11;
		double largTesto = f.larghezza(r, testo, alt);
		double totale = icona_ + 5 + largTesto;
		double sx = x + bl / 2 - totale / 2;
		r.immagine(icona, sx, y + ba / 2 - icona_ / 2, icona_, icona_, Colori.BIANCO);
		f.scrivi(r, testo, sx + icona_ + 5, y + ba / 2 - alt / 2 - 0.5, alt, Colori.BIANCO);
	}

	private void disegnaAccount(RenderBackend r, double mx, double my) {
		double h = hover.valore("acc", dentro(mx, my, accX, accY, accL, accA) || tendinaAperta);
		r.rettangoloArrotondato(accX, accY, accL, accA, 4, Colori.conAlfa(Colori.mescola(AZZURRO, AZZURRO_CHIARO, h), 0.92));
		r.bordoArrotondato(accX, accY, accL, accA, 4, 1, Colori.conAlfa(Colori.BIANCO, 0.35));
		TestaGiocatore.disegna(r, accX + 2, accY + 2, accA - 4);
		FontVoltix f = FontVoltix.get();
		String nome = TestaGiocatore.nome();
		double alt = 10.5;
		double maxNome = accL - (accA + 6) - 16;
		while (nome.length() > 3 && f.larghezza(r, nome, alt) > maxNome) {
			nome = nome.substring(0, nome.length() - 1);
		}
		f.scrivi(r, nome, accX + accA + 4, accY + accA / 2 - alt / 2 - 0.5, alt, Colori.BIANCO);
		r.salva();
		double fx = accX + accL - 12;
		double fy = accY + accA / 2;
		r.sposta(fx, fy);
		r.scala(1);
		r.immagine(ICONA_FRECCIA, -4.5, tendinaAperta ? -3.5 : -4.5, 9, 9, Colori.conAlfa(Colori.BIANCO, 0.85));
		r.ripristina();

		// Pulsante link
		double hl = hover.valore("link", dentro(mx, my, linkX, accY, accA, accA));
		r.rettangoloArrotondato(linkX, accY, accA, accA, 4, Colori.conAlfa(Colori.mescola(AZZURRO, AZZURRO_CHIARO, hl), 0.92));
		r.bordoArrotondato(linkX, accY, accA, accA, 4, 1, Colori.conAlfa(Colori.BIANCO, 0.35));
		r.immagine(ICONA_LINK, linkX + 5, accY + 5, accA - 10, accA - 10, Colori.BIANCO);

		if (tendinaAperta) {
			double ht = hover.valore("tend", dentro(mx, my, tendX, tendY, tendL, tendA));
			r.alone(tendX, tendY, tendL, tendA, 5, 6, Colori.conAlfa(0xFF000000, 0.35));
			r.rettangoloArrotondato(tendX, tendY, tendL, tendA, 5, Colori.mescola(VETRO, 0xE61C2A44, ht));
			r.bordoArrotondato(tendX, tendY, tendL, tendA, 5, 1, Colori.conAlfa(AZZURRO_CHIARO, 0.5));
			r.immagine(ICONA_PERSONE, tendX + 7, tendY + 6, 10, 10, Colori.BIANCO);
			f.scrivi(r, Testi.t("voltix.menu.cambia_account"), tendX + 22, tendY + tendA / 2 - 5.5, 10.5, Colori.BIANCO);
		}
	}

	private void disegnaInAlto(RenderBackend r, double mx, double my) {
		double hl = hover.valore("logo", dentro(mx, my, logoBtnX, topY, topLato, topLato));
		r.rettangoloArrotondato(logoBtnX, topY, topLato, topLato, 4, Colori.mescola(0xE60B1120, 0xF01C2A44, hl));
		r.bordoArrotondato(logoBtnX, topY, topLato, topLato, 4, 1, Colori.conAlfa(AZZURRO_CHIARO, 0.4 + 0.4 * hl));
		r.immagine(LOGO, logoBtnX + 2, topY + 2, topLato - 4, topLato - 4, Colori.BIANCO);

		double hc = hover.valore("chiudi", dentro(mx, my, chiudiX, topY, topLato, topLato));
		r.rettangoloArrotondato(chiudiX, topY, topLato, topLato, 4, Colori.mescola(0xF0000000, 0xF0C0392B, hc));
		r.immagine(ICONA_CHIUDI, chiudiX + 6.5, topY + 6.5, topLato - 13, topLato - 13, Colori.BIANCO);
	}

	@Override
	protected void cliccato(double mx, double my, int pulsante) {
		if (pulsante != 0) {
			return;
		}
		double f = virtuale();
		mx /= f;
		my /= f;
		calcola();
		if (tendinaAperta) {
			tendinaAperta = false;
			if (dentro(mx, my, tendX, tendY, tendL, tendA)) {
				Suoni.clic();
				cambiaAccount();
			}
			return;
		}
		if (dentro(mx, my, bx, by1, bl, ba)) {
			Suoni.clic();
			client.setScreen(new SelectWorldScreen(this));
		} else if (dentro(mx, my, bx, by2, bl, ba)) {
			Suoni.clic();
			client.setScreen(new MultiplayerScreen(this));
		} else if (dentro(mx, my, accX, accY, accL, accA)) {
			Suoni.clic();
			tendinaAperta = true;
		} else if (dentro(mx, my, linkX, accY, accA, accA)) {
			Suoni.clic();
			Sys.openURL(PAGINA_PROGETTO);
		} else if (dentro(mx, my, logoBtnX, topY, topLato, topLato)) {
			Suoni.clic();
			client.setScreen(new SettingsScreen(this, client.options));
		} else if (dentro(mx, my, chiudiX, topY, topLato, topLato)) {
			Suoni.clic();
			client.scheduleStop();
		}
	}

	/**
	 * "Cambia account": chiudiamo il gioco e riapriamo il launcher sulla pagina Account.
	 * Il launcher ci dice dov'è con -Dvoltix.launcher quando avvia il gioco.
	 */
	private void cambiaAccount() {
		String launcher = System.getProperty("voltix.launcher");
		if (launcher == null || !new File(launcher).isFile()) {
			avviso = Testi.t("voltix.menu.senza_launcher");
			avvisoFino = System.currentTimeMillis() + 4000;
			return;
		}
		try {
			new ProcessBuilder(launcher, "--pagina", "account").start();
			client.scheduleStop();
		} catch (Exception e) {
			VoltixClient.LOG.warn("Impossibile riaprire il launcher");
			avviso = Testi.t("voltix.menu.senza_launcher");
			avvisoFino = System.currentTimeMillis() + 4000;
		}
	}

	/** Per la prova automatica: apre la tendina dell'account. */
	public void apriTendina() {
		tendinaAperta = true;
	}

	@Override
	protected void tasto(char carattere, int codice) {
		// Esc chiude solo la tendina: il menu principale non si chiude.
		if (codice == 1) {
			tendinaAperta = false;
		}
	}
}
