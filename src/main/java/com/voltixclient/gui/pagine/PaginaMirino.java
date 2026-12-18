package com.voltixclient.gui.pagine;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.Testi;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.impostazioni.GruppoImpostazioni;
import com.voltixclient.core.impostazioni.Impostazione;
import com.voltixclient.core.mirino.DisegnoMirino;
import com.voltixclient.core.mirino.DisegnoMirino.Specchio;
import com.voltixclient.core.render.RenderBackend;
import com.voltixclient.gui.Pagina;
import com.voltixclient.gui.componenti.Area;
import com.voltixclient.gui.componenti.CampoTesto;
import com.voltixclient.gui.componenti.Hover;
import com.voltixclient.gui.componenti.Icone;
import com.voltixclient.gui.componenti.ListaImpostazioni;
import com.voltixclient.gui.componenti.Suoni;
import com.voltixclient.moduli.visuali.MirinoModulo;
import com.voltixclient.sviluppo.Osservatore;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * L'editor del mirino: una griglia 15x15 dove disegni il tuo mirino pixel per pixel.
 *  - clic sinistro disegna, clic destro cancella
 *  - strumenti: Penna, Cerchio (dal centro al bordo), Linea (dal primo punto all'ultimo)
 *  - specchio: Nessuno, Orizzontale, Verticale, Quadranti (disegni un pezzo, si copia negli altri)
 *  - Annulla / Ripeti / Pulisci / Ripristina, colore con selettore e codice #RRGGBB
 *  - Salva (lista di mirini salvati, clic per caricarli, cestino per toglierli)
 *  - Copia / Incolla: il mirino diventa un codice di testo da condividere
 */
public class PaginaMirino extends Pagina {
	private static final int MAX_STORIA = 50;
	private static final String[] STRUMENTI = {"penna", "cerchio", "linea"};

	private final Hover hover = new Hover(140);
	private final ListaImpostazioni lista = new ListaImpostazioni();
	private final CampoTesto campoColore = new CampoTesto("#FFFFFF", null);
	private final Deque<DisegnoMirino> indietro = new ArrayDeque<>();
	private final Deque<DisegnoMirino> avanti = new ArrayDeque<>();

	private DisegnoMirino disegno;
	private String strumento = "penna";
	private Specchio specchio = Specchio.NESSUNO;

	// Disegno in corso con il mouse
	private int tastoPremuto = -1;
	private DisegnoMirino base;   // com'era il disegno quando hai premuto (per linea e cerchio)
	private int inizioX;
	private int inizioY;
	private int ultimoX = -1;
	private int ultimoY = -1;

	// Zone cliccabili, ricordate durante il disegno
	private Area griglia = new Area(0, 0, 0, 0);
	private Area interruttore = new Area(0, 0, 0, 0);
	private Area bAnnulla, bRipeti, bPulisci, bRipristina, bSalva, bCopia, bIncolla;
	private final Area[] bStrumenti = new Area[3];
	private final Area[] bSpecchi = new Area[4];
	private Area[] bSalvati = new Area[0];
	private Area[] bCestini = new Area[0];
	private Area areaLista = new Area(0, 0, 0, 0);
	private double scorrimento = 0;
	private double massimo = 0;
	private int ultimoColore = 0;

	private String avviso = null;
	private long avvisoFino = 0;

	public PaginaMirino() {
		super("mirino", "mirino");
	}

	private MirinoModulo mirino() {
		return VoltixClient.get().moduli.get(MirinoModulo.class);
	}

	@Override
	public void aperta() {
		disegno = mirino().disegno();
		indietro.clear();
		avanti.clear();
		lista.chiudiTutto();
		tastoPremuto = -1;
	}

	// ------------------------------------------------------------------ disegno della pagina

	@Override
	public void disegna(RenderBackend r, double x, double y, double l, double a, double mx, double my) {
		if (disegno == null) {
			aperta();
		}
		MirinoModulo m = mirino();
		titolo(r, nome(), x, y);
		sottotitolo(r, Testi.t("voltix.pagina.mirino.desc"), x, y);

		// "Usa mirino personalizzato" in alto a destra
		String etichetta = Testi.t("voltix.imp.usa_mirino_personalizzato");
		double lu = r.larghezzaTesto(etichetta) + 36;
		interruttore = new Area(x + l - lu, y + 4, lu, 18);
		r.testo(etichetta, interruttore.x, y + 9, Colori.GRIGIO_CHIARO, false);
		ListaImpostazioni.disegnaInterruttore(r, hover, "usa_mirino", m.personalizzato().attiva() && m.attivo(), x + l - 24, y + 7.5);
		Osservatore.bersaglio("mirino:usa", interruttore);

		// Se il pulsante del mouse è ancora giù, continuiamo a disegnare
		if (tastoPremuto >= 0) {
			if (!Mouse.isButtonDown(tastoPremuto)) {
				fineTratto();
			} else {
				continuaTratto(mx, my);
			}
		}

		double yc = y + 46;
		double lato = Math.max(120, Math.min(a - 46 - 62, Math.min(240, l * 0.42)));
		lato = Math.floor(lato / DisegnoMirino.LATO) * DisegnoMirino.LATO; // ogni cella grande uguale
		disegnaGriglia(r, x, yc, lato, mx, my);

		// Colonna dei pulsanti
		double bx = x + lato + 10;
		double bl = 92;
		double by = yc;
		bAnnulla = pulsante(r, hover, Testi.t("voltix.mirino.annulla"), bx, by, bl, false, mx, my);
		bRipeti = pulsante(r, hover, Testi.t("voltix.mirino.ripeti"), bx, by + 22, bl, false, mx, my);
		bPulisci = pulsante(r, hover, Testi.t("voltix.mirino.pulisci"), bx, by + 44, bl, false, mx, my);
		bRipristina = pulsante(r, hover, Testi.t("voltix.mirino.ripristina"), bx, by + 66, bl, false, mx, my);
		// Colore: quadratino + campo #RRGGBB
		int c = m.colorePenna().colore();
		if (c != ultimoColore && !campoColore.attivo()) {
			campoColore.impostaTesto(Colori.esadecimale(c));
			ultimoColore = c;
		}
		r.rettangoloArrotondato(bx, by + 90, 18, 18, 4, c | 0xFF000000);
		r.bordoArrotondato(bx, by + 90, 18, 18, 4, 1, Colori.conAlfa(Colori.BIANCO, 0.3));
		campoColore.disegna(r, bx + 22, by + 90, bl - 22, 18, mx, my);
		Osservatore.bersaglio("mirino:colore", new Area(bx + 22, by + 90, bl - 22, 18));
		bSalva = pulsante(r, hover, Testi.t("voltix.mirino.salva"), bx, by + 114, bl, true, mx, my);
		bCopia = pulsante(r, hover, Testi.t("voltix.mirino.copia"), bx, by + 136, bl / 2 - 2, false, mx, my);
		bIncolla = pulsante(r, hover, Testi.t("voltix.mirino.incolla"), bx + bl / 2 + 2, by + 136, bl / 2 - 2, false, mx, my);
		Osservatore.bersaglio("mirino:annulla", bAnnulla);
		Osservatore.bersaglio("mirino:ripeti", bRipeti);
		Osservatore.bersaglio("mirino:pulisci", bPulisci);
		Osservatore.bersaglio("mirino:ripristina", bRipristina);
		Osservatore.bersaglio("mirino:salva", bSalva);
		Osservatore.bersaglio("mirino:copia", bCopia);
		Osservatore.bersaglio("mirino:incolla", bIncolla);

		// Sotto la griglia: strumenti e specchio
		double ys = yc + lato + 8;
		r.testo(Testi.t("voltix.mirino.strumento"), x, ys + 5, Colori.GRIGIO, false);
		double xs = x + 62;
		for (int i = 0; i < STRUMENTI.length; i++) {
			String t = Testi.t("voltix.mirino." + STRUMENTI[i]);
			double lb = r.larghezzaTesto(t) + 16;
			bStrumenti[i] = pulsante(r, hover, t, xs, ys, lb, strumento.equals(STRUMENTI[i]), mx, my);
			Osservatore.bersaglio("mirino:strumento:" + STRUMENTI[i], bStrumenti[i]);
			xs += lb + 4;
		}
		ys += 24;
		r.testo(Testi.t("voltix.mirino.specchio"), x, ys + 5, Colori.GRIGIO, false);
		xs = x + 62;
		Specchio[] tutti = Specchio.values();
		for (int i = 0; i < tutti.length; i++) {
			String id = tutti[i].name().toLowerCase();
			String t = Testi.t("voltix.mirino." + id);
			double lb = r.larghezzaTesto(t) + 16;
			bSpecchi[i] = pulsante(r, hover, t, xs, ys, lb, specchio == tutti[i], mx, my);
			Osservatore.bersaglio("mirino:specchio:" + id, bSpecchi[i]);
			xs += lb + 4;
		}

		// A destra: mirini salvati e impostazioni
		double dx = bx + bl + 14;
		double dl = x + l - dx;
		disegnaSalvati(r, dx, yc, dl, mx, my);
		double yl = yc + 112;
		double al = y + a - yl;
		areaLista = new Area(dx, yl, dl, al);
		r.rettangoloArrotondato(dx, yl, dl, al, 8, Colori.CARD);
		r.inizioRitaglio(dx, yl + 4, dl, al - 8);
		MirinoModulo.soloEditor = true;
		double altezza = lista.disegna(r, new Vista(m.impostazioniEditor()), dx + 10, yl + 8 - scorrimento, dl - 20, mx, my);
		MirinoModulo.soloEditor = false;
		r.fineRitaglio();
		massimo = Math.max(0, altezza + 16 - al);
		scorrimento = Math.max(0, Math.min(massimo, scorrimento));

		if (avviso != null && System.currentTimeMillis() < avvisoFino) {
			double w = r.larghezzaTesto(avviso) + 16;
			r.rettangoloArrotondato(x + l / 2 - w / 2, y + a - 18, w, 16, 6, 0xF0101828);
			r.testo(avviso, x + l / 2 - w / 2 + 8, y + a - 14, Colori.BIANCO, false);
		}
	}

	private void disegnaGriglia(RenderBackend r, double x, double y, double lato, double mx, double my) {
		griglia = new Area(x, y, lato, lato);
		Osservatore.bersaglio("mirino:griglia", griglia);
		int n = DisegnoMirino.LATO;
		double cella = lato / n;
		r.rettangoloArrotondato(x - 4, y - 4, lato + 8, lato + 8, 8, Colori.CARD);
		// Scacchiera: si vede cosa è trasparente
		for (int cy = 0; cy < n; cy++) {
			for (int cx = 0; cx < n; cx++) {
				r.rettangolo(x + cx * cella, y + cy * cella, cella, cella, (cx + cy) % 2 == 0 ? 0xFF3A4458 : 0xFF2C3446);
			}
		}
		// Guide del centro (e diagonali leggere)
		double centro = x + lato / 2;
		double centroY = y + lato / 2;
		int guida = Colori.conAlfa(Colori.accento(), 0.55);
		r.linea(centro, y, centro, y + lato, 1, guida);
		r.linea(x, centroY, x + lato, centroY, 1, guida);
		r.linea(x, y, x + lato, y + lato, 0.5, Colori.conAlfa(Colori.accento(), 0.2));
		r.linea(x + lato, y, x, y + lato, 0.5, Colori.conAlfa(Colori.accento(), 0.2));
		// I pixel del disegno
		for (int cy = 0; cy < n; cy++) {
			for (int cx = 0; cx < n; cx++) {
				int c = disegno.get(cx, cy);
				if (c != 0) {
					r.rettangolo(x + cx * cella, y + cy * cella, cella, cella, c);
				}
			}
		}
		// La cella sotto il mouse
		int[] cel = cella(mx, my);
		if (cel != null) {
			r.bordoArrotondato(x + cel[0] * cella, y + cel[1] * cella, cella, cella, 1, 1, Colori.conAlfa(Colori.BIANCO, 0.7));
		}
		// Anteprima in grandezza reale (come nel gioco) in basso a destra della griglia
		r.bordoArrotondato(x - 4, y - 4, lato + 8, lato + 8, 8, 1, Colori.conAlfa(Colori.accento(), 0.15));
	}

	private void disegnaSalvati(RenderBackend r, double x, double y, double l, double mx, double my) {
		r.testo(Testi.t("voltix.mirino.salvati"), x, y + 2, Colori.GRIGIO, false);
		List<String> codici = mirino().salvati().valore();
		bSalvati = new Area[codici.size()];
		bCestini = new Area[codici.size()];
		if (codici.isEmpty()) {
			r.testo(r.accorcia(Testi.t("voltix.mirino.nessun_salvato"), (int) l), x, y + 18, 0xFF56627A, false);
			return;
		}
		double lato = 42;
		int perRiga = Math.max(1, (int) ((l + 6) / (lato + 6)));
		for (int i = 0; i < codici.size(); i++) {
			double cx = x + (i % perRiga) * (lato + 6);
			double cy = y + 14 + (i / perRiga) * (lato + 6);
			if (cy + lato > y + 106) {
				break; // non c'è posto per altri: si vedono i primi
			}
			Area a = new Area(cx, cy, lato, lato);
			bSalvati[i] = a;
			double h = hover.valore("salvato" + i, a.contiene(mx, my));
			r.rettangoloArrotondato(cx, cy, lato, lato, 7, Colori.mescola(Colori.CARD, 0xFF22304A, h));
			r.bordoArrotondato(cx, cy, lato, lato, 7, 1, Colori.conAlfa(Colori.accento(), 0.15 + 0.4 * h));
			DisegnoMirino d = DisegnoMirino.daCodice(codici.get(i));
			if (d != null) {
				double p = (lato - 8) / DisegnoMirino.LATO;
				for (int py = 0; py < DisegnoMirino.LATO; py++) {
					for (int px = 0; px < DisegnoMirino.LATO; px++) {
						int c = d.get(px, py);
						if (c != 0) {
							r.rettangolo(cx + 4 + px * p, cy + 4 + py * p, p, p, c);
						}
					}
				}
			}
			Area cestino = new Area(cx + lato - 13, cy + 2, 11, 11);
			bCestini[i] = cestino;
			if (h > 0.05) {
				Icone.disegna(r, "cestino", cestino.x + 5.5, cestino.y + 5.5, 8, Colori.conAlfa(0xFFFF6B6B, h));
			}
			Osservatore.bersaglio("mirino:salvato:" + i, a);
			Osservatore.bersaglio("mirino:cestino:" + i, cestino);
		}
	}

	/** La cella della griglia sotto il mouse, o null. */
	private int[] cella(double mx, double my) {
		if (!griglia.contiene(mx, my)) {
			return null;
		}
		double c = griglia.l / DisegnoMirino.LATO;
		int x = (int) ((mx - griglia.x) / c);
		int y = (int) ((my - griglia.y) / c);
		return DisegnoMirino.dentro(x, y) ? new int[]{x, y} : null;
	}

	// ------------------------------------------------------------------ disegnare col mouse

	private int colore() {
		return tastoPremuto == 1 ? 0 : (mirino().colorePenna().colore() | 0xFF000000);
	}

	private void inizioTratto(int[] cel, int pulsante) {
		ricorda();
		tastoPremuto = pulsante;
		base = disegno.copia();
		inizioX = cel[0];
		inizioY = cel[1];
		ultimoX = -1;
		ultimoY = -1;
		applica(cel[0], cel[1]);
	}

	private void continuaTratto(double mx, double my) {
		int[] cel = cella(mx, my);
		if (cel != null) {
			applica(cel[0], cel[1]);
		}
	}

	private void applica(int x, int y) {
		if (x == ultimoX && y == ultimoY) {
			return;
		}
		if ("penna".equals(strumento)) {
			// Se il mouse salta delle celle (movimento veloce), le uniamo con una linea.
			if (ultimoX >= 0) {
				disegno.linea(ultimoX, ultimoY, x, y, colore(), specchio);
			} else {
				disegno.dipingi(x, y, colore(), specchio);
			}
		} else {
			disegno = base.copia();
			if ("linea".equals(strumento)) {
				disegno.linea(inizioX, inizioY, x, y, colore(), specchio);
			} else {
				disegno.cerchio(inizioX, inizioY, x, y, colore(), specchio);
			}
		}
		ultimoX = x;
		ultimoY = y;
	}

	private void fineTratto() {
		tastoPremuto = -1;
		salvaDisegno();
	}

	/** Mette il disegno attuale nella storia (per Annulla) e svuota "Ripeti". */
	private void ricorda() {
		indietro.push(disegno.copia());
		while (indietro.size() > MAX_STORIA) {
			indietro.removeLast();
		}
		avanti.clear();
	}

	/** Il disegno diventa il mirino vero (e si salva nella configurazione). */
	private void salvaDisegno() {
		mirino().impostaDisegno(disegno);
		Osservatore.evento("mirino celle=" + disegno.elencoPieni());
	}

	private void cambia(DisegnoMirino nuovo) {
		ricorda();
		disegno = nuovo;
		salvaDisegno();
	}

	private void avvisa(String chiave) {
		avviso = Testi.t(chiave);
		avvisoFino = System.currentTimeMillis() + 2500;
		Osservatore.evento("avviso " + chiave);
	}

	// ------------------------------------------------------------------ clic e tasti

	@Override
	public boolean cliccato(double mx, double my, int pulsante) {
		MirinoModulo m = mirino();
		boolean scrivendo = campoColore.attivo();
		if (campoColore.cliccato(mx, my)) {
			return true;
		}
		if (scrivendo) {
			applicaColoreScritto();
		}
		int[] cel = cella(mx, my);
		if (cel != null && (pulsante == 0 || pulsante == 1)) {
			inizioTratto(cel, pulsante);
			return true;
		}
		if (pulsante != 0) {
			return areaLista.contiene(mx, my) && lista.cliccato(mx, my, pulsante);
		}
		if (interruttore.contiene(mx, my)) {
			Suoni.clic();
			boolean acceso = m.personalizzato().attiva() && m.attivo();
			if (acceso) {
				m.personalizzato().imposta(false);
			} else {
				m.personalizzato().imposta(true);
				if (!m.attivo()) {
					m.impostaAttivo(true); // accendere il mirino personalizzato accende anche la mod Mirino
				}
			}
			return true;
		}
		if (bAnnulla != null && bAnnulla.contiene(mx, my)) {
			Suoni.clic();
			if (!indietro.isEmpty()) {
				avanti.push(disegno.copia());
				disegno = indietro.pop();
				salvaDisegno();
			}
			return true;
		}
		if (bRipeti.contiene(mx, my)) {
			Suoni.clic();
			if (!avanti.isEmpty()) {
				indietro.push(disegno.copia());
				disegno = avanti.pop();
				salvaDisegno();
			}
			return true;
		}
		if (bPulisci.contiene(mx, my)) {
			Suoni.clic();
			cambia(new DisegnoMirino());
			return true;
		}
		if (bRipristina.contiene(mx, my)) {
			Suoni.clic();
			cambia(DisegnoMirino.predefinito());
			return true;
		}
		if (bSalva.contiene(mx, my)) {
			Suoni.clic();
			if (disegno.vuoto()) {
				avvisa("voltix.mirino.vuoto");
			} else if (m.salvati().valore().contains(disegno.codice())) {
				avvisa("voltix.mirino.gia_salvato");
			} else if (m.salvati().aggiungi(disegno.codice())) {
				avvisa("voltix.mirino.salvato");
			} else {
				avvisa("voltix.mirino.pieno");
			}
			return true;
		}
		if (bCopia.contiene(mx, my)) {
			Suoni.clic();
			Screen.setClipboard(disegno.codice());
			avvisa("voltix.mirino.copiato");
			return true;
		}
		if (bIncolla.contiene(mx, my)) {
			Suoni.clic();
			DisegnoMirino d = DisegnoMirino.daCodice(Screen.getClipboard());
			if (d == null) {
				avvisa("voltix.mirino.codice_non_valido");
			} else {
				cambia(d);
				avvisa("voltix.mirino.incollato");
			}
			return true;
		}
		for (int i = 0; i < STRUMENTI.length; i++) {
			if (bStrumenti[i] != null && bStrumenti[i].contiene(mx, my)) {
				Suoni.clic();
				strumento = STRUMENTI[i];
				return true;
			}
		}
		for (int i = 0; i < bSpecchi.length; i++) {
			if (bSpecchi[i] != null && bSpecchi[i].contiene(mx, my)) {
				Suoni.clic();
				specchio = Specchio.values()[i];
				return true;
			}
		}
		for (int i = 0; i < bSalvati.length; i++) {
			if (bCestini[i] != null && bCestini[i].contiene(mx, my)) {
				Suoni.clic();
				m.salvati().togli(i);
				avvisa("voltix.mirino.eliminato");
				return true;
			}
			if (bSalvati[i] != null && bSalvati[i].contiene(mx, my)) {
				Suoni.clic();
				DisegnoMirino d = DisegnoMirino.daCodice(m.salvati().valore().get(i));
				if (d != null) {
					cambia(d);
				}
				return true;
			}
		}
		return areaLista.contiene(mx, my) && lista.cliccato(mx, my, pulsante);
	}

	@Override
	public void rilasciato(double mx, double my, int pulsante) {
		if (tastoPremuto == pulsante) {
			continuaTratto(mx, my);
			fineTratto();
		}
	}

	@Override
	public void rotellina(double mx, double my, int direzione) {
		if (areaLista.contiene(mx, my)) {
			scorrimento = Math.max(0, Math.min(massimo, scorrimento - direzione * 24));
		}
	}

	@Override
	public boolean tasto(char carattere, int codice) {
		if (campoColore.attivo()) {
			boolean invio = codice == Keyboard.KEY_RETURN;
			campoColore.tasto(carattere, codice);
			if (invio) {
				applicaColoreScritto();
			}
			return true;
		}
		boolean ctrl = Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL);
		if (ctrl && codice == Keyboard.KEY_Z && !indietro.isEmpty()) {
			avanti.push(disegno.copia());
			disegno = indietro.pop();
			salvaDisegno();
			return true;
		}
		if (ctrl && codice == Keyboard.KEY_Y && !avanti.isEmpty()) {
			indietro.push(disegno.copia());
			disegno = avanti.pop();
			salvaDisegno();
			return true;
		}
		return false;
	}

	/** "#FF8800" (o "FF8800") scritto nel campo → colore della penna. */
	private void applicaColoreScritto() {
		String t = campoColore.testo().trim().replace("#", "");
		if (t.matches("[0-9a-fA-F]{6}")) {
			mirino().colorePenna().imposta(0xFF000000 | Integer.parseInt(t, 16));
		} else {
			avvisa("voltix.mirino.colore_non_valido");
			ultimoColore = 0; // rimette il testo del colore attuale
		}
		campoColore.impostaAttivo(false);
	}

	/** Un "gruppo" che contiene solo le impostazioni dell'editor (per mostrarle con la solita lista). */
	private static final class Vista extends GruppoImpostazioni {
		Vista(List<Impostazione<?>> impostazioni) {
			super("mirino");
			for (Impostazione<?> i : impostazioni) {
				aggiungi(i);
			}
		}
	}
}
