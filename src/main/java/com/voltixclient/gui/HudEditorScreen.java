package com.voltixclient.gui;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.Testi;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.modulo.ModuloHud;
import com.voltixclient.core.render.RenderBackend;
import com.voltixclient.gui.componenti.Area;
import com.voltixclient.gui.componenti.Hover;
import com.voltixclient.gui.componenti.Suoni;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.Window;
import org.lwjgl.input.Keyboard;

import java.util.List;

/**
 * L'editor dell'HUD: si trascinano gli elementi con il mouse.
 *
 * Lavora con le stesse coordinate dell'HUD di gioco (la "scala GUI" di Minecraft),
 * così quello che vedi qui è esattamente quello che vedrai giocando.
 *  - vicino ai bordi o al centro dello schermo l'elemento si "aggancia" (snap)
 *    e compaiono le linee guida azzurre
 *  - tieni premuto Shift per spostarlo liberamente, senza aggancio
 *  - tasto destro su un elemento = torna alla posizione iniziale
 */
public class HudEditorScreen extends Screen {
	/** Entro quanti pixel scatta l'aggancio. */
	private static final int AGGANCIO = 5;

	private final Screen precedente;
	private final Hover hover = new Hover(120);

	private ModuloHud trascinato = null;
	private int offsetX;
	private int offsetY;
	// Le linee guida da mostrare in questo momento (-1 = nessuna).
	private int guidaX = -1;
	private int guidaY = -1;

	private Area pulsanteRipristina = new Area(0, 0, 0, 0);
	private Area pulsanteFatto = new Area(0, 0, 0, 0);

	public HudEditorScreen(Screen precedente) {
		this.precedente = precedente;
	}

	private static RenderBackend r() {
		return VoltixClient.get().render;
	}

	private List<ModuloHud> elementi() {
		return VoltixClient.get().moduli.hud();
	}

	/** L'elemento sotto il mouse (l'ultimo disegnato sta sopra, quindi cerchiamo al contrario). */
	private ModuloHud sotto(int mx, int my) {
		List<ModuloHud> lista = elementi();
		for (int i = lista.size() - 1; i >= 0; i--) {
			ModuloHud m = lista.get(i);
			if (m.attivo() && areaDi(m).contiene(mx, my)) {
				return m;
			}
		}
		return null;
	}

	private Area areaDi(ModuloHud m) {
		RenderBackend r = r();
		return new Area(m.pixelX(r, width), m.pixelY(r, height), m.larghezza(r), m.altezza(r));
	}

	// ------------------------------------------------------------------
	// Disegno
	// ------------------------------------------------------------------

	@Override
	public void render(int mx, int my, float delta) {
		RenderBackend r = r();
		r.impostaPixelPerUnita(new Window(client).getScaleFactor());

		// Sfondo: in gioco lo scuriamo appena, nel menu principale usiamo un colore pieno.
		if (client.world == null) {
			r.gradienteVerticale(0, 0, width, height, 0xFF101A2E, Colori.BLU_NOTTE);
		} else {
			r.rettangolo(0, 0, width, height, 0x50000000);
		}
		// Le linee di centro, appena visibili, per orientarsi.
		r.rettangolo(width / 2.0 - 0.5, 0, 1, height, 0x14FFFFFF);
		r.rettangolo(0, height / 2.0 - 0.5, width, 1, 0x14FFFFFF);

		if (trascinato != null) {
			trascina(mx, my);
		}

		ModuloHud sopra = trascinato != null ? trascinato : sotto(mx, my);
		for (ModuloHud m : elementi()) {
			if (!m.attivo()) {
				continue;
			}
			Area a = areaDi(m);
			com.voltixclient.sviluppo.Osservatore.bersaglio("hud:" + m.id(), a.x, a.y, a.l, a.a,
				new net.minecraft.client.util.Window(client).getScaleFactor());
			double h = hover.valore(m, m == sopra);
			// riquadro dell'elemento: tratteggio leggero, azzurro quando ci passi sopra
			r.rettangolo(a.x - 2, a.y - 2, a.l + 4, a.a + 4, Colori.conAlfa(Colori.accento(), 0.06 + 0.10 * h));
			r.bordoArrotondato(a.x - 2, a.y - 2, a.l + 4, a.a + 4, 2, 1, Colori.conAlfa(Colori.accento(), 0.30 + 0.60 * h));
			r.salva();
			r.sposta(a.x, a.y);
			m.disegna(r, true);
			r.ripristina();
		}

		// Linee guida dell'aggancio
		if (trascinato != null) {
			if (guidaX >= 0) {
				r.rettangolo(guidaX - 0.5, 0, 1, height, Colori.accento());
			}
			if (guidaY >= 0) {
				r.rettangolo(0, guidaY - 0.5, width, 1, Colori.accento());
			}
		}

		// Etichetta con il nome dell'elemento sotto il mouse
		if (sopra != null) {
			Area a = areaDi(sopra);
			String nome = sopra.nome();
			double lt = r.larghezzaTesto(nome) + 8;
			double ex = Math.max(2, Math.min(width - lt - 2, a.x + (a.l - lt) / 2));
			double ey = a.y - 16 >= 2 ? a.y - 16 : a.y + a.a + 4;
			r.rettangoloArrotondato(ex, ey, lt, 12, 3, Colori.conAlfa(Colori.BLU_NOTTE, 0.92));
			r.testo(nome, ex + 4, ey + 2, Colori.accento(), false);
		}

		disegnaBarra(r, mx, my);
	}

	/** In basso: i pulsanti e, sopra, una riga di suggerimenti. */
	private void disegnaBarra(RenderBackend r, int mx, int my) {
		String ripristina = Testi.t("voltix.editor.ripristina");
		String fatto = Testi.t("voltix.editor.fatto");
		double lr = r.larghezzaTesto(ripristina) + 14;
		double lf = r.larghezzaTesto(fatto) + 18;
		double l = lr + lf + 14;
		double x = (width - l) / 2;
		double y = height - 26;
		r.rettangoloArrotondato(x, y, l, 22, 8, Colori.conAlfa(Colori.BLU_NOTTE, 0.9));
		r.bordoArrotondato(x, y, l, 22, 8, 1, Colori.conAlfa(Colori.accento(), 0.3));

		pulsanteRipristina = new Area(x + 4, y + 3, lr, 16);
		double h1 = hover.valore("ripristina", pulsanteRipristina.contiene(mx, my));
		r.rettangoloArrotondato(pulsanteRipristina.x, pulsanteRipristina.y, lr, 16, 5, Colori.mescola(0xFF1A2438, 0xFF2A3854, h1));
		r.testo(ripristina, pulsanteRipristina.x + 7, y + 7, Colori.GRIGIO_CHIARO, false);

		pulsanteFatto = new Area(pulsanteRipristina.x + lr + 6, y + 3, lf, 16);
		com.voltixclient.sviluppo.Osservatore.bersaglio("hud:fatto", pulsanteFatto.x, pulsanteFatto.y, pulsanteFatto.l, pulsanteFatto.a,
			new net.minecraft.client.util.Window(client).getScaleFactor());
		double h2 = hover.valore("fatto", pulsanteFatto.contiene(mx, my));
		if (h2 > 0.01) {
			r.alone(pulsanteFatto.x, pulsanteFatto.y, lf, 16, 5, 3, Colori.conAlfa(Colori.accento(), 0.4 * h2));
		}
		r.rettangoloArrotondato(pulsanteFatto.x, pulsanteFatto.y, lf, 16, 5, Colori.accento());
		r.testo(fatto, pulsanteFatto.x + 9, y + 7, Colori.BLU_NOTTE, false);

		// Suggerimenti (accorciati se lo schermo è stretto)
		String aiuto = r.accorcia(Testi.t("voltix.editor.aiuto"), width - 20);
		double la = r.larghezzaTesto(aiuto) + 12;
		double ay = y - 16;
		r.rettangoloArrotondato((width - la) / 2, ay, la, 12, 4, Colori.conAlfa(Colori.BLU_NOTTE, 0.75));
		r.testo(aiuto, (width - la) / 2 + 6, ay + 2, Colori.GRIGIO_CHIARO, false);
	}

	// ------------------------------------------------------------------
	// Trascinamento con aggancio
	// ------------------------------------------------------------------

	private void trascina(int mx, int my) {
		RenderBackend r = r();
		int l = trascinato.larghezza(r);
		int a = trascinato.altezza(r);
		int x = Math.max(0, Math.min(width - l, mx - offsetX));
		int y = Math.max(0, Math.min(height - a, my - offsetY));
		guidaX = -1;
		guidaY = -1;

		boolean libero = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
		if (!libero) {
			// Orizzontale: bordo sinistro, centro, bordo destro
			if (x <= AGGANCIO) {
				x = 0;
				guidaX = 0;
			} else if (Math.abs(x + l / 2 - width / 2) <= AGGANCIO) {
				x = width / 2 - l / 2;
				guidaX = width / 2;
			} else if (Math.abs(x + l - width) <= AGGANCIO) {
				x = width - l;
				guidaX = width - 1;
			}
			// Verticale: bordo in alto, centro, bordo in basso
			if (y <= AGGANCIO) {
				y = 0;
				guidaY = 0;
			} else if (Math.abs(y + a / 2 - height / 2) <= AGGANCIO) {
				y = height / 2 - a / 2;
				guidaY = height / 2;
			} else if (Math.abs(y + a - height) <= AGGANCIO) {
				y = height - a;
				guidaY = height - 1;
			}
		}
		// Salviamo la posizione IN PROPORZIONE allo schermo.
		trascinato.impostaPosizione(x / (double) width, y / (double) height);
	}

	@Override
	protected void mouseClicked(int mx, int my, int pulsante) {
		if (pulsante == 0 && pulsanteFatto.contiene(mx, my)) {
			Suoni.clic();
			chiudi();
			return;
		}
		if (pulsante == 0 && pulsanteRipristina.contiene(mx, my)) {
			Suoni.clic();
			for (ModuloHud m : elementi()) {
				m.ripristinaPosizione();
			}
			return;
		}
		ModuloHud m = sotto(mx, my);
		if (m == null) {
			return;
		}
		if (pulsante == 0) {
			Area a = areaDi(m);
			trascinato = m;
			offsetX = (int) (mx - a.x);
			offsetY = (int) (my - a.y);
		} else if (pulsante == 1) {
			Suoni.clic();
			m.ripristinaPosizione();
		}
	}

	@Override
	protected void mouseReleased(int mx, int my, int pulsante) {
		trascinato = null;
		guidaX = -1;
		guidaY = -1;
	}

	@Override
	protected void keyPressed(char carattere, int codice) {
		if (codice == Keyboard.KEY_ESCAPE) {
			chiudi();
		}
	}

	private void chiudi() {
		VoltixClient.get().config.salva();
		client.setScreen(precedente);
	}

	@Override
	public void removed() {
		VoltixClient.get().config.salva();
	}

	@Override
	public boolean shouldPauseGame() {
		return false;
	}
}
