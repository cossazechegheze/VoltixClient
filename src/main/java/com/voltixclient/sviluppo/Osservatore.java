package com.voltixclient.sviluppo;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.modulo.Modulo;
import com.voltixclient.moduli.visuali.FreelookModulo;
import com.voltixclient.moduli.visuali.ZoomModulo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SOLO PER LE PROVE CON INPUT VERI (-Dvoltix.osserva=1). Non preme niente e non cambia niente:
 * scrive nel log lo stato del gioco e dove sono i pulsanti, così il programma di prova
 * (tools/ProvaInput) può premere tasti e mouse VERI con Windows e controllare cosa è successo.
 *
 * Righe nel log:
 *   [Voltix stato] schermata=ClickGuiScreen mondo=si prospettiva=0 hud=si zoom=no freelook=no ...
 *   [Voltix bersaglio] nome x y larghezza altezza      (pixel della finestra, origine in alto a sinistra)
 *   [Voltix evento] testo                             (cose successe: mod accesa, impostazione cambiata...)
 */
public final class Osservatore {
	public static final boolean ATTIVO = !System.getProperty("voltix.osserva", "").isEmpty();

	private static String ultimoStato = "";
	private static final Map<String, String> bersagli = new LinkedHashMap<>();
	private static final Map<String, String> scritti = new LinkedHashMap<>();
	private static int contatore = 0;

	private Osservatore() {
	}

	/** Un'area cliccabile in unità di una schermata Voltix (ppu = pixel per unità). */
	public static void bersaglio(String nome, double x, double y, double l, double a, int ppu) {
		if (!ATTIVO) {
			return;
		}
		bersagli.put(nome, Math.round(x * ppu) + " " + Math.round(y * ppu) + " " + Math.round(l * ppu) + " " + Math.round(a * ppu));
	}

	/** La più grande inclinazione da colpo (gradi) vista nell'ultimo mezzo secondo (Hurt Cam). */
	private static volatile float inclinazioneMax = 0;
	private static volatile long inclinazioneQuando = 0;

	public static void inclinazione(float gradi) {
		if (!ATTIVO) {
			return;
		}
		long ora = System.currentTimeMillis();
		if (ora - inclinazioneQuando > 500 || Math.abs(gradi) > inclinazioneMax) {
			inclinazioneMax = Math.abs(gradi);
			inclinazioneQuando = ora;
		}
	}

	/** Pixel per unità della schermata Voltix aperta (lo aggiorna SchermataVoltix a ogni frame). */
	public static int ppu = 1;

	/** Un'area cliccabile di una schermata Voltix (nelle sue unità). */
	public static void bersaglio(String nome, com.voltixclient.gui.componenti.Area a) {
		bersaglio(nome, a.x, a.y, a.l, a.a, ppu);
	}

	/** Un'area cliccabile già in pixel della finestra. */
	public static void bersaglioPixel(String nome, int x, int y, int l, int a) {
		if (ATTIVO) {
			bersagli.put(nome, x + " " + y + " " + l + " " + a);
		}
	}

	public static void evento(String testo) {
		if (ATTIVO) {
			System.out.println("[Voltix evento] " + testo);
		}
	}

	/** A ogni tick: scrive lo stato se è cambiato e i bersagli nuovi o spostati. */
	public static void tick() {
		if (!ATTIVO) {
			return;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		VoltixClient v = VoltixClient.get();
		if (v == null) {
			return;
		}
		Screen s = mc.currentScreen;
		StringBuilder b = new StringBuilder();
		b.append("schermata=").append(nomeSchermata(s));
		b.append(" mondo=").append(mc.world != null && mc.player != null ? "si" : "no");
		b.append(" prospettiva=").append(mc.options.perspective);
		b.append(" hud=").append(v.hudNascosto ? "no" : "si");
		b.append(" zoom=").append(v.moduli.get(ZoomModulo.class).zoomando() ? "si" : "no");
		b.append(" freelook=").append(v.moduli.get(FreelookModulo.class).usando() ? "si" : "no");
		b.append(" voltix=").append(v.server.collegato() ? "si" : "no");
		b.append(" corona=").append(mc.player != null && v.utenti.mostraCorona(mc.player.getUuid()) ? "si" : "no");
		b.append(" logo=").append(mc.player != null && v.utenti.mostraLogo(mc.player.getUuid()) ? "si" : "no");
		if (s instanceof com.voltixclient.gui.ClickGuiScreen) {
			b.append(' ').append(((com.voltixclient.gui.ClickGuiScreen) s).descrizioneProva());
		}
		boolean colpito = mc.player != null && mc.player.hurtTime > 0;
		b.append(" colpito=").append(colpito ? "si" : "no");
		if (colpito) {
			// arrotondato a 1 grado: cambia poco, così il log non si riempie
			b.append(" inclinazione=").append(System.currentTimeMillis() - inclinazioneQuando < 500 ? Math.round(inclinazioneMax) : 0);
		}
		StringBuilder spente = new StringBuilder();
		for (Modulo m : v.moduli.tutti()) {
			if (!m.attivo()) {
				spente.append(spente.length() == 0 ? "" : ",").append(m.id());
			}
		}
		b.append(" spente=").append(spente.length() == 0 ? "-" : spente);
		String stato = b.toString();
		if (!stato.equals(ultimoStato)) {
			ultimoStato = stato;
			System.out.println("[Voltix stato] " + stato);
			scritti.clear(); // schermata nuova: riscriviamo tutti i bersagli
		}
		// I pulsanti normali di Minecraft (menu Giocatore singolo, Crea mondo...).
		if (s != null && ++contatore % 10 == 0) {
			pulsantiMinecraft(mc, s);
		}
		for (Map.Entry<String, String> e : bersagli.entrySet()) {
			if (!e.getValue().equals(scritti.get(e.getKey()))) {
				scritti.put(e.getKey(), e.getValue());
				System.out.println("[Voltix bersaglio] " + e.getKey() + " " + e.getValue());
			}
		}
		// Bersagli spariti (es. card nascoste dalla ricerca). Solo se in questo tick è stato
		// disegnato almeno un frame Voltix, altrimenti a pochi FPS sembrerebbero spariti tutti.
		boolean disegnato = false;
		for (String k : bersagli.keySet()) {
			if (!k.startsWith("mc:")) {
				disegnato = true;
				break;
			}
		}
		if (disegnato) {
			java.util.Iterator<String> it = scritti.keySet().iterator();
			while (it.hasNext()) {
				String k = it.next();
				if (!k.startsWith("mc:") && !bersagli.containsKey(k)) {
					it.remove();
					System.out.println("[Voltix bersaglio-via] " + k);
				}
			}
		}
		bersagli.clear();
	}

	/** Nel gioco vero i nomi delle classi di Minecraft sono offuscati (class_391): diamo nomi leggibili. */
	private static String nomeSchermata(Screen s) {
		if (s == null) {
			return "nessuna";
		}
		if (s instanceof net.minecraft.client.gui.screen.world.SelectWorldScreen) {
			return "SelectWorldScreen";
		}
		if (s instanceof net.minecraft.client.gui.screen.world.CreateWorldScreen) {
			return "CreateWorldScreen";
		}
		if (s instanceof net.minecraft.client.gui.screen.GameMenuScreen) {
			return "GameMenuScreen";
		}
		if (s instanceof net.minecraft.client.gui.screen.SettingsScreen) {
			return "SettingsScreen";
		}
		if (s instanceof net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen) {
			return "MultiplayerScreen";
		}
		if (s instanceof net.minecraft.client.gui.screen.ChatScreen) {
			return "ChatScreen";
		}
		if (s instanceof net.minecraft.client.gui.screen.DownloadingTerrainScreen || s instanceof net.minecraft.client.gui.screen.ProgressScreen) {
			return "Caricamento";
		}
		if (s instanceof net.minecraft.client.gui.screen.TitleScreen) {
			return "TitleScreen";
		}
		return s.getClass().getSimpleName();
	}

	@SuppressWarnings("unchecked")
	private static void pulsantiMinecraft(MinecraftClient mc, Screen s) {
		int scala = new net.minecraft.client.util.Window(mc).getScaleFactor();
		Class<?> c = s.getClass();
		while (c != null && c != Object.class) {
			for (Field f : c.getDeclaredFields()) {
				if (List.class.isAssignableFrom(f.getType())) {
					try {
						f.setAccessible(true);
						Object lista = f.get(s);
						if (!(lista instanceof List)) {
							continue;
						}
						for (Object o : (List<Object>) lista) {
							if (o instanceof ButtonWidget) {
								ButtonWidget p = (ButtonWidget) o;
								if (p.visible) {
									bersaglioPixel("mc:" + p.message, p.x * scala, p.y * scala, p.getWidth() * scala, 20 * scala);
								}
							}
						}
					} catch (ReflectiveOperationException | RuntimeException ignorato) {
						// campo non leggibile: pazienza
					}
				}
			}
			c = c.getSuperclass();
		}
	}
}
