package com.voltixclient.gui.pagine;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.Testi;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.config.GestoreConfig;
import com.voltixclient.core.render.RenderBackend;
import com.voltixclient.gui.Pagina;
import com.voltixclient.gui.componenti.Area;
import com.voltixclient.gui.componenti.CampoTesto;
import com.voltixclient.gui.componenti.Hover;
import com.voltixclient.gui.componenti.Icone;
import com.voltixclient.gui.componenti.Suoni;

import java.util.ArrayList;
import java.util.List;

/**
 * La pagina "Profili": salva la configurazione attuale con un nome
 * (es. "PvP", "Bedwars") e ricaricala quando vuoi.
 * I profili sono file in config/voltixclient/profili/.
 */
public class PaginaProfili extends Pagina {
	private final CampoTesto nome = new CampoTesto(Testi.t("voltix.profili.nome"), "profili");
	private final Hover hover = new Hover(140);
	private List<String> profili = new ArrayList<>();
	private Area areaSalva = new Area(0, 0, 0, 0);
	private final List<Object[]> zone = new ArrayList<>();

	/** Il messaggio sotto il campo (es. "Profilo salvato") e quando sparisce. */
	private String messaggio = "";
	private boolean messaggioErrore = false;
	private long fineMessaggio = 0;
	/** Per eliminare serve un secondo clic entro 3 secondi. */
	private String daEliminare = null;
	private long fineConferma = 0;
	private double scorrimento = 0;
	private double massimo = 0;

	public PaginaProfili() {
		super("profili", "profili");
	}

	private GestoreConfig config() {
		return VoltixClient.get().config;
	}

	@Override
	public void aperta() {
		profili = config().elencoProfili();
		daEliminare = null;
	}

	private void avvisa(String chiave, boolean errore, Object... argomenti) {
		messaggio = Testi.t(chiave, argomenti);
		messaggioErrore = errore;
		fineMessaggio = System.currentTimeMillis() + 3000;
	}

	@Override
	public void disegna(RenderBackend r, double x, double y, double l, double a, double mx, double my) {
		titolo(r, nome(), x, y);
		sottotitolo(r, Testi.t("voltix.pagina.profili.desc"), x, y);

		// Campo nome + pulsante Salva
		double lc = Math.min(260, l - 110);
		nome.disegna(r, x, y + 46, lc, 18, mx, my);
		areaSalva = pulsante(r, hover, Testi.t("voltix.profili.salva"), x + lc + 8, y + 46, 100, true, mx, my);
		if (System.currentTimeMillis() < fineMessaggio) {
			r.testo(messaggio, x, y + 70, messaggioErrore ? 0xFFF87171 : 0xFF34D399, false);
		}
		if (daEliminare != null && System.currentTimeMillis() > fineConferma) {
			daEliminare = null;
		}

		// Elenco dei profili salvati
		double ly = y + 86;
		double la = a - 86;
		r.testo(Testi.t("voltix.profili.salvati", profili.size()), x, ly, Colori.GRIGIO, false);
		ly += 14;
		la -= 14;
		zone.clear();
		if (profili.isEmpty()) {
			r.rettangoloArrotondato(x, ly, Math.min(400, l), 40, 8, Colori.CARD);
			r.testo(Testi.t("voltix.profili.vuoto"), x + 12, ly + 16, Colori.GRIGIO, false);
			return;
		}
		double lr = Math.min(400, l);
		massimo = Math.max(0, profili.size() * 30 - la);
		scorrimento = Math.max(0, Math.min(massimo, scorrimento));
		r.inizioRitaglio(x - 4, ly, lr + 8, la);
		double ry = ly - scorrimento;
		for (String p : profili) {
			r.rettangoloArrotondato(x, ry, lr, 26, 7, Colori.CARD);
			Icone.disegna(r, "profili", x + 13, ry + 13, 10, Colori.accento());
			r.testo(r.accorcia(p, (int) lr - 190), x + 26, ry + 9, Colori.BIANCO, false);
			boolean conferma = p.equals(daEliminare);
			Area carica = pulsante(r, hover, Testi.t("voltix.profili.carica"), x + lr - 168, ry + 4, 76, true, mx, my);
			Area elimina = pulsante(r, hover, Testi.t(conferma ? "voltix.profili.sicuro" : "voltix.profili.elimina"),
				x + lr - 86, ry + 4, 80, false, mx, my);
			if (conferma) {
				r.bordoArrotondato(elimina.x, elimina.y, elimina.l, elimina.a, 6, 1, 0xFFF87171);
			}
			zone.add(new Object[]{carica, p, "carica"});
			zone.add(new Object[]{elimina, p, "elimina"});
			ry += 30;
		}
		r.fineRitaglio();
	}

	@Override
	public boolean cliccato(double mx, double my, int pulsante) {
		nome.cliccato(mx, my);
		if (areaSalva.contiene(mx, my)) {
			salva();
			return true;
		}
		for (Object[] z : zone) {
			if (!((Area) z[0]).contiene(mx, my)) {
				continue;
			}
			String p = (String) z[1];
			Suoni.clic();
			if ("carica".equals(z[2])) {
				if (config().caricaProfilo(p)) {
					avvisa("voltix.profili.caricato", false, p);
				} else {
					avvisa("voltix.profili.errore", true);
				}
			} else if (p.equals(daEliminare)) {
				config().eliminaProfilo(p);
				daEliminare = null;
				profili = config().elencoProfili();
				avvisa("voltix.profili.eliminato", false, p);
			} else {
				daEliminare = p;
				fineConferma = System.currentTimeMillis() + 3000;
			}
			return true;
		}
		return false;
	}

	private void salva() {
		Suoni.clic();
		String sicuro = GestoreConfig.nomeSicuro(nome.testo());
		if (sicuro.isEmpty()) {
			avvisa("voltix.profili.nome_vuoto", true);
			return;
		}
		if (config().salvaProfilo(sicuro)) {
			avvisa("voltix.profili.salvato", false, sicuro);
			nome.impostaTesto("");
			nome.impostaAttivo(false);
			profili = config().elencoProfili();
		} else {
			avvisa("voltix.profili.errore", true);
		}
	}

	@Override
	public boolean tasto(char carattere, int codice) {
		if (nome.attivo() && codice == 28) { // Invio = salva
			salva();
			return true;
		}
		return nome.tasto(carattere, codice);
	}

	@Override
	public void rotellina(double mx, double my, int direzione) {
		scorrimento = Math.max(0, Math.min(massimo, scorrimento - direzione * 30));
	}
}
