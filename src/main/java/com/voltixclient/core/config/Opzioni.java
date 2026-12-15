package com.voltixclient.core.config;

import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.impostazioni.GruppoImpostazioni;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.impostazioni.ImpColore;
import com.voltixclient.core.impostazioni.ImpNumero;

/** Le opzioni generali, mostrate nelle pagine Generale, Menu principale, Temi e Preferenze. */
public class Opzioni {

	/** Pagina "Generale": aspetto dell'HUD. */
	public static class Generale extends GruppoImpostazioni {
		public final ImpBooleana sfondoHud = aggiungi(new ImpBooleana("sfondo_hud", true));
		public final ImpNumero opacitaSfondo = aggiungi(new ImpNumero("opacita_sfondo", 45, 0, 100, 5));
		public final ImpBooleana ombraTesto = aggiungi(new ImpBooleana("ombra_testo", true));
		public final ImpNumero arrotondamento = aggiungi(new ImpNumero("arrotondamento", 3, 0, 6, 1));
		public final ImpColore coloreTesto = aggiungi(new ImpColore("colore_testo", Colori.BIANCO));
		/** Amici, cosmetici e logo Voltix. Spente = il gioco non contatta mai il server Voltix. */
		public final ImpBooleana funzioniOnline = aggiungi(new ImpBooleana("funzioni_online", true));

		public Generale() {
			super("generale");
		}
	}

	/** Pagina "Menu principale": il menu iniziale del gioco. */
	public static class MenuPrincipale extends GruppoImpostazioni {
		/** Vero = menu di VoltixClient; falso = menu normale di Minecraft. */
		public final ImpBooleana menuVoltix = aggiungi(new ImpBooleana("menu_voltix", true));
		/** L'alone azzurro che "respira" attorno al logo. */
		public final ImpBooleana aloneLogo = aggiungi(new ImpBooleana("alone_logo", true));

		public MenuPrincipale() {
			super("menu_principale");
		}
	}

	/** Pagina "Temi": il colore d'accento. */
	public static class Tema extends GruppoImpostazioni {
		public final ImpColore accento = aggiungi(new ImpColore("accento", Colori.AZZURRO));

		public Tema() {
			super("tema");
		}
	}

	/** Pagina "Preferenze": come si comporta il menu. */
	public static class Preferenze extends GruppoImpostazioni {
		public final ImpBooleana animazioni = aggiungi(new ImpBooleana("animazioni", true));
		public final ImpBooleana scorrimentoFluido = aggiungi(new ImpBooleana("scorrimento_fluido", true));
		public final ImpNumero oscuraSfondo = aggiungi(new ImpNumero("oscura_sfondo", 60, 0, 100, 5));
		public final ImpBooleana suoni = aggiungi(new ImpBooleana("suoni_click", true));

		public Preferenze() {
			super("preferenze");
		}
	}

	public final Generale generale = new Generale();
	public final MenuPrincipale menuPrincipale = new MenuPrincipale();
	public final Tema tema = new Tema();
	public final Preferenze preferenze = new Preferenze();

	public GruppoImpostazioni[] gruppi() {
		return new GruppoImpostazioni[]{generale, menuPrincipale, tema, preferenze};
	}
}
