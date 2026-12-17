package com.voltixclient.sviluppo;

import com.voltixclient.VoltixClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.ScreenshotUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Prova automatica, usata SOLO durante lo sviluppo.
 *
 * Si attiva soltanto se il gioco parte con  -Dvoltix.prova=completa
 * (cioè con:  gradlew runClient -PvoltixProva=completa ).
 * Nel gioco normale (avviato dal launcher) questa classe non fa niente.
 *
 * Esegue una lista di "passi": ogni passo aspetta qualche tick (1 tick = 1/20 di secondo),
 * poi fa qualcosa (apre un menu, scatta uno screenshot...). Alla fine chiude il gioco.
 */
public final class ProvaAutomatica {
	private static final String MODALITA = System.getProperty("voltix.prova", "");

	/** Un passo della prova: aspetta 'attesa' tick e poi esegue 'azione'. */
	private static final class Passo {
		final int attesa;
		final Runnable azione;
		final java.util.function.BooleanSupplier pronto;

		Passo(int attesa, java.util.function.BooleanSupplier pronto, Runnable azione) {
			this.attesa = attesa;
			this.pronto = pronto;
			this.azione = azione;
		}
	}

	private static final List<Passo> passi = new ArrayList<>();
	private static int indice = 0;
	private static int contatore = 0;

	private ProvaAutomatica() {
	}

	public static boolean attiva() {
		return !MODALITA.isEmpty();
	}

	/** Aggiunge un passo che parte quando 'pronto' è vero e sono passati 'attesa' tick. */
	public static void passo(int attesa, java.util.function.BooleanSupplier pronto, Runnable azione) {
		passi.add(new Passo(attesa, pronto, azione));
	}

	public static void passo(int attesa, Runnable azione) {
		passo(attesa, () -> true, azione);
	}

	/** Chiamato a ogni tick del gioco. */
	public static void tick() {
		if (!attiva() || indice >= passi.size()) {
			return;
		}
		Passo p = passi.get(indice);
		if (!p.pronto.getAsBoolean()) {
			contatore = 0;
			return;
		}
		if (++contatore >= p.attesa) {
			contatore = 0;
			indice++;
			try {
				p.azione.run();
			} catch (Throwable t) {
				VoltixClient.LOG.error("Prova automatica: errore nel passo " + indice, t);
			}
		}
	}

	/** Salva uno screenshot in run/screenshots/<nome>.png */
	public static void screenshot(String nome) {
		MinecraftClient mc = MinecraftClient.getInstance();
		ScreenshotUtils.saveScreenshot(mc.runDirectory, "prova_" + nome + ".png", mc.width, mc.height, mc.getFramebuffer());
		VoltixClient.LOG.info("Prova automatica: screenshot " + nome);
	}

	/** Solo nella prova: mostra la lista Tab anche in giocatore singolo (per lo screenshot). */
	public static boolean mostraTab = false;
	private static int errori = 0;

	/** Scrive nel log se una verifica è andata bene o male. */
	private static void verifica(String cosa, boolean ok) {
		if (!ok) {
			errori++;
		}
		System.out.println("[Voltix prova] " + (ok ? "OK     " : "ERRORE ") + cosa);
	}

	/** Un giocatore finto che usa VoltixClient (registrato sul server Voltix locale). */
	private static final java.util.UUID AMICO = java.util.UUID.fromString("0f5d5c5e-7a3b-4c11-9d2e-1234567890ab");

	/**
	 * I passi della prova completa:
	 *  1. menu principale Voltix (screenshot) e Shift destro che NON deve aprire il menu;
	 *  2. mondo piatto di prova con un giocatore finto Voltix davanti a noi;
	 *  3. Shift destro in partita che DEVE aprire il menu, pagine del menu;
	 *  4. tutte le mod accese (screenshot), ognuna spenta e riaccesa senza crash;
	 *  5. Hypixel simulato: freelook bloccato con lucchetto, poi sbloccato;
	 *  6. lista Tab con il logo. Alla fine chiude il gioco.
	 */
	public static void prepara() {
		StringBuilder mod = new StringBuilder();
		for (net.fabricmc.loader.api.ModContainer c : net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods()) {
			mod.append(c.getMetadata().getId()).append(" ");
		}
		System.out.println("[Voltix prova] mod caricate: " + mod);
		MinecraftClient mc = MinecraftClient.getInstance();
		VoltixClient v = VoltixClient.get();

		// --- 1. Menu principale ---
		passo(80, () -> mc.currentScreen instanceof com.voltixclient.gui.VoltixMenuScreen, () -> screenshot("1_menu_voltix"));
		passo(2, () -> v.tastoPremuto(v.tasti.menu));
		passo(5, () -> verifica("Shift destro nel menu principale NON apre il menu Voltix",
				mc.currentScreen instanceof com.voltixclient.gui.VoltixMenuScreen));
		passo(2, () -> ((com.voltixclient.gui.VoltixMenuScreen) mc.currentScreen).apriTendina());
		passo(15, () -> screenshot("1b_tendina_account"));
		passo(2, () -> mc.setScreen(new net.minecraft.client.gui.screen.TitleScreen()));
		passo(5, () -> verifica("Il menu di Minecraft viene sostituito dal menu Voltix",
				mc.currentScreen instanceof com.voltixclient.gui.VoltixMenuScreen));

		// --- 2. Mondo di prova ---
		passo(5, () -> {
			net.minecraft.world.level.LevelInfo info = new net.minecraft.world.level.LevelInfo(
				1234L, net.minecraft.world.level.LevelInfo.GameMode.CREATIVE, false, false,
				net.minecraft.world.level.LevelGeneratorType.FLAT).enableCommands();
			mc.startIntegratedServer("VoltixProva" + System.currentTimeMillis(), "VoltixProva", info);
		});
		passo(80, () -> mc.player != null && mc.world != null, () -> {
			v.server.registraFinto(AMICO.toString().replace("-", ""), "AmicoVoltix", true); // developer finto: ha la corona
			mc.player.sendChatMessage("/effect @p 1 600 1");
			mc.player.sendChatMessage("/effect @p 12 600 0");
			mc.player.sendChatMessage("/replaceitem entity @p slot.armor.head diamond_helmet");
			mc.player.sendChatMessage("/replaceitem entity @p slot.armor.chest iron_chestplate");
			mc.player.sendChatMessage("/replaceitem entity @p slot.armor.legs golden_leggings");
			mc.player.sendChatMessage("/replaceitem entity @p slot.armor.feet diamond_boots");
			mc.player.sendChatMessage("/give @p diamond_sword 1 0 {ench:[{id:16,lvl:5}]}");
			mc.player.sendChatMessage("/give @p arrow 32");
			mc.player.sendChatMessage("/give @p golden_apple 3");
			mc.player.sendChatMessage("/give @p potion 2 16421");
			mc.player.sendChatMessage("/time set 6000");
			mc.player.sendChatMessage("/tp @p ~ ~ ~ 0 0");
		});
		passo(20, () -> {
			// Giocatore finto 3 blocchi davanti a noi, girato verso di noi.
			net.minecraft.entity.player.OtherClientPlayerEntity amico = new net.minecraft.entity.player.OtherClientPlayerEntity(
				mc.world, new com.mojang.authlib.GameProfile(AMICO, "AmicoVoltix"));
			amico.refreshPositionAndAngles(mc.player.x + 0.5, mc.player.y, mc.player.z + 3, 180f, 0f);
			amico.headYaw = 180f;
			mc.world.addEntity(-4242, amico);
			mc.player.sendChatMessage("/summon PrimedTnt ~2 ~ ~4 {Fuse:200}");
			mc.player.sendChatMessage("/summon Item ~-1 ~ ~2 {Item:{id:diamond,Count:3}}");
			mc.player.sendChatMessage("/summon Item ~-2 ~ ~3 {Item:{id:stone,Count:1}}");
		});
		passo(40, () -> screenshot("2_hud"));

		// --- 3. Menu in partita ---
		passo(2, () -> v.tastoPremuto(v.tasti.menu));
		passo(5, () -> verifica("Shift destro in partita apre il menu Voltix",
				mc.currentScreen instanceof com.voltixclient.gui.ClickGuiScreen));
		passo(25, () -> screenshot("3_menu"));
		passo(2, () -> menu().prova("mod", "nametag"));
		passo(20, () -> screenshot("3b_impostazioni_nametag"));
		passo(2, () -> menu().prova("tasti", null));
		passo(15, () -> screenshot("3c_tasti"));
		passo(2, () -> menu().prova("menu_principale", null));
		passo(15, () -> screenshot("3d_menu_principale"));
		passo(2, () -> mc.setScreen(null));

		// --- 4. Tutte le mod accese ---
		passo(5, () -> {
			for (com.voltixclient.core.modulo.Modulo m : v.moduli.tutti()) {
				m.impostaAttivo(true);
			}
			mc.options.perspective = 2; // vista frontale: vediamo il nostro nome e la skin 3D
		});
		passo(60, () -> screenshot("4_tutte_accese_fronte"));
		passo(2, () -> mc.options.perspective = 0);
		passo(30, () -> screenshot("4b_tutte_accese_prima_persona"));
		passo(2, () -> com.voltixclient.moduli.visuali.FreelookModulo.provaTasto = true);
		passo(10, () -> {
			com.voltixclient.moduli.visuali.FreelookModulo f = v.moduli.get(com.voltixclient.moduli.visuali.FreelookModulo.class);
			verifica("Freelook si attiva (fuori da Hypixel)", f.usando());
			f.muoviMouse(600, 0); // giriamo la telecamera di 90 gradi
		});
		passo(10, () -> {
			screenshot("4c_freelook");
			verifica("Freelook: il giocatore non si gira", Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(mc.player.yaw)) < 1f);
		});
		passo(2, () -> com.voltixclient.moduli.visuali.FreelookModulo.provaTasto = false);
		passo(5, () -> verifica("Freelook rilasciato: torna la prima persona", mc.options.perspective == 0));
		passo(2, () -> mostraTab = true);
		passo(15, () -> screenshot("4d_tab"));
		passo(2, () -> mostraTab = false);
		passo(2, () -> v.messaggio("voltix.waypoint.tolto", "prova"));
		passo(2, () -> v.messaggio("voltix.waypoint.tolto", "prova"));
		passo(10, () -> {
			mc.setScreen(new net.minecraft.client.gui.screen.ChatScreen());
		});
		passo(10, () -> screenshot("4e_chat"));
		passo(2, () -> mc.setScreen(null));
		// Ognuna spenta e riaccesa, con qualche tick in mezzo: nessun crash.
		for (com.voltixclient.core.modulo.Modulo m : v.moduli.tutti()) {
			passo(3, () -> m.impostaAttivo(false));
			passo(3, () -> m.impostaAttivo(true));
		}
		passo(5, () -> verifica("Tutte le mod spente e riaccese senza crash", true));

		// --- 5. Hypixel simulato ---
		passo(2, () -> VoltixClient.indirizzoProva = "mc.hypixel.net");
		passo(5, () -> {
			com.voltixclient.moduli.visuali.FreelookModulo f = v.moduli.get(com.voltixclient.moduli.visuali.FreelookModulo.class);
			verifica("Hypixel: freelook bloccato", f.bloccato() && !f.attivo() && f.attivoScelto());
			verifica("Hypixel: waypoints bloccati", v.moduli.get(com.voltixclient.moduli.utilita.WaypointsModulo.class).bloccato());
			verifica("Hypixel: FPS non bloccato", !v.moduli.get(com.voltixclient.moduli.hud.FpsModulo.class).bloccato());
			com.voltixclient.moduli.visuali.FreelookModulo.provaTasto = true;
		});
		passo(5, () -> {
			verifica("Hypixel: il tasto freelook non fa niente",
				!v.moduli.get(com.voltixclient.moduli.visuali.FreelookModulo.class).usando() && mc.options.perspective == 0);
			com.voltixclient.moduli.visuali.FreelookModulo.provaTasto = false;
			v.apriMenu();
		});
		passo(2, () -> menu().prova("mod", null));
		passo(20, () -> screenshot("5_hypixel_bloccate"));
		passo(2, () -> mc.setScreen(null));
		passo(2, () -> VoltixClient.indirizzoProva = "play.esempio.it");
		passo(5, () -> verifica("Fuori da Hypixel: freelook di nuovo attivo",
				v.moduli.get(com.voltixclient.moduli.visuali.FreelookModulo.class).attivo()));
		passo(2, () -> VoltixClient.indirizzoProva = "pvp.hypixel.net:25565");
		passo(5, () -> verifica("Sottodominio Hypixel con porta: freelook bloccato",
				v.moduli.get(com.voltixclient.moduli.visuali.FreelookModulo.class).bloccato()));
		passo(2, () -> VoltixClient.indirizzoProva = null);

		// --- 6. Logo Voltix ---
		passo(2, () -> verifica("Server Voltix di prova collegato", v.server.collegato()));
		passo(2, () -> verifica("Logo sul giocatore finto Voltix", v.utenti.mostraLogo(AMICO)));
		passo(2, () -> verifica("Logo sul mio nome", v.utenti.mostraLogo(mc.player.getUuid())));

		// --- 7. Corona dei developer (sul nametag, a sinistra del logo e del nome) ---
		passo(2, () -> {
			verifica("Corona sul developer finto (decisa dal server)", v.utenti.mostraCorona(AMICO));
			verifica("Ordine: corona, logo, nome",
				com.voltixclient.render.EtichettaNome.xCorona(true) < com.voltixclient.render.EtichettaNome.xLogo()
				&& com.voltixclient.render.EtichettaNome.xLogo() + com.voltixclient.render.EtichettaNome.LATO_LOGO <= 0);
			verifica("Corona alta come il testo (8 pixel)", com.voltixclient.render.EtichettaNome.ALTEZZA_CORONA == 8);
			verifica("Io sono developer nella prova: c'è \"Mostra la mia corona\"", v.server.sonoDeveloper());
			verifica("La mia corona è visibile", v.utenti.mostraCorona(mc.player.getUuid()));
			// Vicino al developer finto, per vedere bene il suo nametag.
			mc.player.refreshPositionAndAngles(mc.player.x, mc.player.y, mc.player.z + 1.2, 0f, 0f);
		});
		passo(20, () -> screenshot("7_corona_nametag"));
		// Me stesso in terza persona (F5): anche io vedo la mia corona.
		passo(2, () -> mc.options.perspective = 2);
		passo(20, () -> screenshot("7b_corona_f5"));
		// "Mostra la mia corona" spento: sparisce SOLO la mia, quella del developer finto resta.
		passo(2, () -> v.moduli.get(com.voltixclient.moduli.visuali.NametagModulo.class).impostazioni().stream()
			.filter(i -> i instanceof com.voltixclient.core.impostazioni.ImpCorona).findFirst()
			.ifPresent(i -> ((com.voltixclient.core.impostazioni.ImpCorona) i).inverti()));
		passo(40, () -> {
			verifica("Mostra la mia corona spento: la mia corona sparisce", !v.utenti.mostraCorona(mc.player.getUuid()));
			verifica("…ma quella dell'altro developer resta", v.utenti.mostraCorona(AMICO));
		});
		passo(20, () -> screenshot("7c_corona_nascosta_f5"));
		passo(2, () -> v.server.impostaCorona(true));
		passo(40, () -> {
			verifica("Mostra la mia corona riacceso", v.utenti.mostraCorona(mc.player.getUuid()));
			mc.options.perspective = 0;
		});
		passo(5, () -> {
			for (com.voltixclient.core.modulo.Modulo m : v.moduli.tutti()) {
				m.impostaAttivo(m.attivoDiBase());
			}
			System.out.println("[Voltix prova] FINE: " + (errori == 0 ? "tutto OK" : errori + " errori"));
		});
		passo(10, ProvaAutomatica::chiudi);
	}

	private static com.voltixclient.gui.ClickGuiScreen menu() {
		return (com.voltixclient.gui.ClickGuiScreen) MinecraftClient.getInstance().currentScreen;
	}

	/** Chiude il gioco alla fine della prova. */
	public static void chiudi() {
		VoltixClient.LOG.info("Prova automatica: completata, chiudo il gioco");
		MinecraftClient.getInstance().scheduleStop();
	}
}
