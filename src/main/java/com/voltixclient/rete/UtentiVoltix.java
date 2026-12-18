package com.voltixclient.rete;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.voltixclient.VoltixClient;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ricorda quali giocatori usano VoltixClient (per il logo sul nome e il mantello).
 *
 * Per non fare troppe richieste al server:
 *  - ogni risposta resta valida 10 minuti (la "cache");
 *  - i giocatori nuovi si mettono in fila e si chiedono tutti insieme ogni 2 secondi,
 *    massimo 100 alla volta.
 */
public final class UtentiVoltix {
	/** Chi NON usa VoltixClient lo ricontrolliamo ogni 10 minuti. */
	private static final long VALIDITA_MS = 10 * 60 * 1000;
	/**
	 * Chi usa VoltixClient ogni minuto (dalla 2.0.4): così se un developer spegne o accende
	 * "Mostra la mia corona" (o cambia il logo) tutti lo vedono entro un minuto.
	 */
	static final long VALIDITA_VOLTIX_MS = 60 * 1000;

	/** Le informazioni su un giocatore. */
	public static final class Info {
		public final boolean voltix;
		public final boolean logo;
		public final boolean mantello;
		/** Corona da developer: la decide SOLO il server (developer verificati che la mostrano). */
		public final boolean corona;
		final long scadenza;

		Info(boolean voltix, boolean logo, boolean mantello, boolean corona) {
			this.voltix = voltix;
			this.logo = logo;
			this.mantello = mantello;
			this.corona = corona;
			this.scadenza = System.currentTimeMillis() + (voltix ? VALIDITA_VOLTIX_MS : VALIDITA_MS);
		}
	}

	private final ServerVoltix server;
	private final Map<String, Info> cache = new ConcurrentHashMap<>();
	private final Set<String> inFila = ConcurrentHashMap.newKeySet();
	private volatile boolean richiestaInCorso = false;
	private int contatoreTick = 0;

	public UtentiVoltix(ServerVoltix server) {
		this.server = server;
	}

	/** Da UUID con i trattini a 32 caratteri senza trattini (come li vuole il server). */
	public static String chiave(UUID uuid) {
		return uuid.toString().replace("-", "").toLowerCase();
	}

	/** Vero se sono io (il giocatore che sta usando questo gioco). */
	private static boolean sonoIo(UUID uuid) {
		MinecraftClient mc = MinecraftClient.getInstance();
		return mc.player != null && uuid.equals(mc.player.getUuid());
	}

	/**
	 * Il giocatore deve mostrare il logo Voltix accanto al nome?
	 * Solo chi usa VoltixClient lo vede (gli altri vedono un nome normale).
	 */
	public boolean mostraLogo(UUID uuid) {
		if (uuid == null) {
			return false;
		}
		if (sonoIo(uuid)) {
			return server.collegato() && server.mioLogo;
		}
		Info i = info(uuid);
		return i != null && i.voltix && i.logo;
	}

	/**
	 * Il giocatore ha la corona da developer sul nametag?
	 * Per me: lo dice il server quando accedo. Per gli altri: la risposta del server in cache.
	 */
	public boolean mostraCorona(UUID uuid) {
		if (uuid == null) {
			return false;
		}
		if (sonoIo(uuid)) {
			return server.miaCoronaVisibile();
		}
		Info i = info(uuid);
		return i != null && i.voltix && i.corona;
	}

	/** Il giocatore ha scelto il mantello Voltix? */
	public boolean mostraMantello(UUID uuid) {
		if (uuid == null) {
			return false;
		}
		if (sonoIo(uuid)) {
			return server.collegato() && server.mioMantello;
		}
		Info i = info(uuid);
		return i != null && i.voltix && i.mantello;
	}

	/** Le informazioni dalla cache; se mancano (o sono vecchie) le mettiamo in fila. */
	public Info info(UUID uuid) {
		String k = chiave(uuid);
		Info i = cache.get(k);
		if (i == null || i.scadenza < System.currentTimeMillis()) {
			if (server.collegato()) {
				inFila.add(k);
			}
		}
		return i;
	}

	/** A ogni tick: ogni 2 secondi mandiamo la fila al server. */
	public void tick() {
		if (++contatoreTick < 40 || richiestaInCorso || inFila.isEmpty() || !server.collegato()) {
			return;
		}
		contatoreTick = 0;
		final List<String> lotto = new ArrayList<>();
		for (String k : inFila) {
			lotto.add(k);
			if (lotto.size() == 100) {
				break;
			}
		}
		inFila.removeAll(lotto);
		richiestaInCorso = true;
		server.inBackground(() -> {
			try {
				JsonObject risposta = server.controlla(lotto);
				if (risposta == null) {
					return;
				}
				for (String k : lotto) {
					JsonElement e = risposta.get(k);
					if (e != null && e.isJsonObject()) {
						JsonObject o = e.getAsJsonObject();
						cache.put(k, leggiInfo(o));
					} else {
						cache.put(k, new Info(false, false, false, false)); // non usa VoltixClient
					}
				}
			} catch (Exception e) {
				VoltixClient.LOG.info("Server Voltix: controllo giocatori non riuscito");
			} finally {
				richiestaInCorso = false;
			}
		});
	}

	/** Una voce della risposta del server: {logo, mantello, corona}. Senza "corona" → niente corona. */
	static Info leggiInfo(JsonObject o) {
		return new Info(true, bool(o, "logo", true), bool(o, "mantello", false), bool(o, "corona", false));
	}

	private static boolean bool(JsonObject o, String nome, boolean base) {
		return o.has(nome) && o.get(nome).isJsonPrimitive() ? o.get(nome).getAsBoolean() : base;
	}
}
