package com.voltixclient;

import com.voltixclient.core.Testi;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.config.GestoreConfig;
import com.voltixclient.core.config.Opzioni;
import com.voltixclient.core.modulo.GestoreModuli;
import com.voltixclient.core.regole.GestoreRegole;
import com.voltixclient.core.modulo.ModuloHud;
import com.voltixclient.core.modulo.ModuloTestoHud;
import com.voltixclient.core.tasti.Tasti;
import com.voltixclient.moduli.hud.ArmaturaModulo;
import com.voltixclient.moduli.hud.ComboModulo;
import com.voltixclient.moduli.hud.ContatoreOggettiModulo;
import com.voltixclient.moduli.hud.ContatorePozioniModulo;
import com.voltixclient.moduli.hud.IndirizzoServerModulo;
import com.voltixclient.moduli.hud.SaturazioneModulo;
import com.voltixclient.moduli.hud.TempoGiocoModulo;
import com.voltixclient.moduli.utilita.ChatModulo;
import com.voltixclient.moduli.utilita.TabModulo;
import com.voltixclient.moduli.utilita.WaypointsModulo;
import com.voltixclient.moduli.visuali.ColoreColpoModulo;
import com.voltixclient.moduli.visuali.ColoreIncantesimoModulo;
import com.voltixclient.moduli.visuali.FisicaOggettiModulo;
import com.voltixclient.moduli.visuali.FreelookModulo;
import com.voltixclient.moduli.visuali.MantelliPesantiModulo;
import com.voltixclient.moduli.visuali.MotionBlurModulo;
import com.voltixclient.moduli.visuali.NametagModulo;
import com.voltixclient.moduli.visuali.ParticelleModulo;
import com.voltixclient.moduli.visuali.PozioniLucentiModulo;
import com.voltixclient.moduli.visuali.Skin3DModulo;
import com.voltixclient.moduli.visuali.TntCountdownModulo;
import com.voltixclient.moduli.hud.CoordinateModulo;
import com.voltixclient.moduli.hud.CpsModulo;
import com.voltixclient.moduli.hud.FpsModulo;
import com.voltixclient.moduli.hud.KeystrokesModulo;
import com.voltixclient.moduli.hud.OrologioModulo;
import com.voltixclient.moduli.hud.PingModulo;
import com.voltixclient.moduli.hud.PozioniModulo;
import com.voltixclient.moduli.visuali.EvidenziazioneModulo;
import com.voltixclient.moduli.visuali.FullbrightModulo;
import com.voltixclient.moduli.visuali.MirinoModulo;
import com.voltixclient.moduli.visuali.ZoomModulo;
import com.voltixclient.render.Render189;
import com.voltixclient.rete.ServerVoltix;
import com.voltixclient.rete.UtentiVoltix;
import com.voltixclient.sviluppo.ProvaAutomatica;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.LiteralText;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.util.Window;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;

/**
 * Il punto di partenza di VoltixClient.
 * Minecraft chiama onInitializeClient() una sola volta, all'avvio del gioco.
 *
 * Questa classe tiene insieme tutto: moduli, tasti, opzioni e configurazione.
 * Da qualsiasi parte del codice si arriva qui con VoltixClient.get().
 */
public class VoltixClient implements ClientModInitializer {
	public static final String MOD_ID = "voltixclient";
	public static final String NOME = "VoltixClient";
	public static final String VERSIONE = "2.0.4";
	public static final Logger LOG = LogManager.getLogger(NOME);

	/** Le immagini della mod (in src/main/resources/assets/voltixclient/). */
	public static final String ICONA = "voltixclient:icon.png";
	public static final String LOGO = "voltixclient:voltixclient-logo-512.png";

	private static VoltixClient istanza;

	public final GestoreModuli moduli = new GestoreModuli();
	public final Tasti tasti = new Tasti();
	public final Opzioni opzioni = new Opzioni();
	public final Render189 render = new Render189();
	public GestoreConfig config;
	/** Il collegamento al server Voltix (amici, logo, mantello, regole). */
	public final ServerVoltix server = new ServerVoltix();
	/** Chi usa VoltixClient (per il logo accanto al nome). */
	public final UtentiVoltix utenti = new UtentiVoltix(server);
	/** Le regole dei server (es. niente freelook su Hypixel). */
	public GestoreRegole regole;

	/** Solo per la prova automatica: fa finta di essere su questo server (es. "mc.hypixel.net"). */
	public static String indirizzoProva = null;

	/** Vero quando l'HUD è nascosto con il tasto H. */
	public boolean hudNascosto = false;

	public static VoltixClient get() {
		return istanza;
	}

	@Override
	public void onInitializeClient() {
		istanza = this;

		// Il core usa le traduzioni del gioco (file .lang).
		Testi.impostaTraduttore(I18n::translate);
		ModuloTestoHud.stile = opzioni.generale;

		registraModuli();

		// config/voltixclient.json, nella cartella del gioco (istanza Voltix del launcher).
		File cartellaConfig = new File(MinecraftClient.getInstance().runDirectory, "config");
		config = new GestoreConfig(cartellaConfig, moduli, tasti, opzioni);
		config.carica();
		regole = new GestoreRegole(moduli, new File(cartellaConfig, "voltixclient"));
		regole.carica();
		Colori.impostaAccento(opzioni.tema.accento.colore());

		LOG.info(NOME + " " + VERSIONE + " avviato con " + moduli.tutti().size() + " moduli");
		if (ProvaAutomatica.attiva()) {
			ProvaAutomatica.prepara();
		}
	}

	private void registraModuli() {
		// HUD
		moduli.registra(new FpsModulo());
		moduli.registra(new CpsModulo());
		moduli.registra(new PingModulo());
		moduli.registra(new KeystrokesModulo());
		moduli.registra(new ArmaturaModulo());
		moduli.registra(new OrologioModulo());
		moduli.registra(new CoordinateModulo());
		moduli.registra(new PozioniModulo());
		moduli.registra(new ContatoreOggettiModulo());
		moduli.registra(new ContatorePozioniModulo());
		moduli.registra(new SaturazioneModulo());
		moduli.registra(new ComboModulo());
		moduli.registra(new TempoGiocoModulo());
		moduli.registra(new IndirizzoServerModulo());
		// Visuali
		moduli.registra(new ZoomModulo());
		moduli.registra(new MirinoModulo());
		moduli.registra(new EvidenziazioneModulo());
		moduli.registra(new FullbrightModulo());
		moduli.registra(new FreelookModulo());
		moduli.registra(new com.voltixclient.moduli.visuali.HurtCamModulo());
		moduli.registra(new ColoreColpoModulo());
		moduli.registra(new MotionBlurModulo());
		moduli.registra(new ParticelleModulo());
		moduli.registra(new FisicaOggettiModulo());
		moduli.registra(new TntCountdownModulo());
		moduli.registra(new PozioniLucentiModulo());
		moduli.registra(new Skin3DModulo());
		moduli.registra(new ColoreIncantesimoModulo());
		moduli.registra(new MantelliPesantiModulo());
		moduli.registra(new NametagModulo());
		// Utilità
		moduli.registra(new WaypointsModulo());
		moduli.registra(new ChatModulo());
		moduli.registra(new TabModulo());
	}

	// ------------------------------------------------------------------
	// Eventi chiamati dai mixin
	// ------------------------------------------------------------------

	/** A ogni tick del gioco (20 volte al secondo). */
	public static void onTick() {
		if (istanza != null) {
			MinecraftClient mc = MinecraftClient.getInstance();
			// Le regole dipendono dal server in cui siamo ("" = menu o giocatore singolo).
			ServerInfo s = mc.world != null ? mc.getCurrentServerEntry() : null;
			String indirizzo = s != null && s.address != null ? s.address : "";
			istanza.regole.aggiorna(indirizzoProva != null ? indirizzoProva : indirizzo);
			istanza.moduli.tick();
			istanza.server.tick();
			istanza.utenti.tick();
		}
		ProvaAutomatica.tick();
		com.voltixclient.sviluppo.Osservatore.tick();
	}

	/**
	 * Quando viene premuto un tasto. Il menu di VoltixClient si apre SOLO in
	 * partita (mondo caricato e nessuna schermata aperta), mai nel menu principale.
	 */
	public void tastoPremuto(int tasto) {
		MinecraftClient mc = MinecraftClient.getInstance();
		boolean inGioco = mc.currentScreen == null && mc.world != null && mc.player != null;
		if (tasto == tasti.menu && inGioco) {
			apriMenu();
		} else if (tasto == tasti.nascondiHud && inGioco && tasti.nascondiHud > 0) {
			hudNascosto = !hudNascosto;
		}
	}

	/** Apre il menu di VoltixClient (ClickGUI). */
	public void apriMenu() {
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.setScreen(new com.voltixclient.gui.ClickGuiScreen(mc.currentScreen));
	}

	/** Scrive un messaggio in chat che vede solo il giocatore (es. "Freelook spenta su questo server"). */
	public void messaggio(String chiave, Object... argomenti) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.inGameHud == null || mc.player == null) {
			return;
		}
		String testo = "\u00a7b[Voltix]\u00a7r " + Testi.t(chiave, argomenti);
		mc.inGameHud.getChatHud().addMessage(new LiteralText(testo));
	}

	/** Disegna gli elementi HUD attivi (chiamato dall'InGameHudMixin). */
	public void disegnaHud() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (hudNascosto || mc.options.debugEnabled || mc.currentScreen instanceof com.voltixclient.gui.HudEditorScreen) {
			return;
		}
		Window finestra = new Window(mc);
		render.impostaPixelPerUnita(finestra.getScaleFactor());
		for (ModuloHud m : moduli.hud()) {
			if (!m.attivo()) {
				continue;
			}
			render.salva();
			render.sposta(m.pixelX(render, finestra.getWidth()), m.pixelY(render, finestra.getHeight()));
			m.disegna(render, false);
			render.ripristina();
		}
	}

	/** Alla chiusura del gioco: salviamo tutto. */
	public void allaChiusura() {
		moduli.get(FullbrightModulo.class).ripristinaGamma();
		config.salva();
		LOG.info("Configurazione salvata, arrivederci!");
	}
}
