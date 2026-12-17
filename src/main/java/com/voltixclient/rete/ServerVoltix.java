package com.voltixclient.rete;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.voltixclient.VoltixClient;
import net.minecraft.client.MinecraftClient;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Parla con il server Voltix (https://voltix.cossazechegheze.com).
 *
 * COME FACCIAMO A DIMOSTRARE CHI SIAMO, SENZA DARE IL NOSTRO TOKEN A VOLTIX?
 * Usiamo lo stesso trucco dei server Minecraft:
 *  1. chiediamo a Voltix una "sfida" (serverId, un numero a caso);
 *  2. diciamo a MOJANG "sto entrando nel server <serverId>" (questo lo fa
 *     Minecraft stesso, con il suo sistema di sessione: il token va SOLO a Mojang);
 *  3. Voltix chiede a Mojang "questo giocatore è entrato in <serverId>?".
 *     Se Mojang dice sì, Voltix ci dà un suo "biglietto" (token Voltix).
 * Il token Voltix lo teniamo solo in memoria, finché il gioco è aperto.
 *
 * Tutto succede in un thread a parte, così il gioco non si blocca mai.
 * Se il server non risponde, semplicemente le funzioni online non ci sono.
 */
public final class ServerVoltix {
	/** Per le prove in locale: -Dvoltix.server=http://127.0.0.1:8787 */
	public static final String INDIRIZZO = System.getProperty("voltix.server", "https://voltix.cossazechegheze.com");
	private static final int ATTESA_MS = 8000;
	private static final long OGNI_PRESENZA_MS = 2 * 60 * 1000;

	private final ExecutorService lavoratore = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "VoltixClient-Rete");
		t.setDaemon(true); // non tiene aperto il gioco quando si chiude
		return t;
	});

	private volatile String token = null;
	private volatile String mioUuid = null;
	private volatile boolean accessoInCorso = false;
	private volatile long ultimoTentativo = 0;
	private volatile long ultimaPresenza = 0;

	/** I cosmetici che ho scelto io (dal launcher): logo sul nome e mantello. */
	public volatile boolean mioLogo = true;
	public volatile boolean mioMantello = false;
	/** La mia corona da developer: null = non sono un developer collegato (lo dice il server). */
	private volatile Boolean miaCorona = null;

	/** Vero se il server dice che sono un developer collegato (solo allora c'è "Mostra la mia corona"). */
	public boolean sonoDeveloper() {
		return collegato() && miaCorona != null;
	}

	/** La mia corona è visibile? (solo se il server mi riconosce come developer) */
	public boolean miaCoronaVisibile() {
		return collegato() && Boolean.TRUE.equals(miaCorona);
	}

	/**
	 * "Mostra la mia corona": chiede al server di cambiarla. Il server cambia SOLO la mia
	 * (quella dell'UUID del mio token) e risponde 403 se non sono developer.
	 */
	public void impostaCorona(final boolean visibile) {
		if (!sonoDeveloper()) {
			return;
		}
		final Boolean prima = miaCorona;
		miaCorona = visibile; // subito, così l'interruttore risponde; se il server dice no, torniamo indietro
		inBackground(() -> {
			try {
				JsonObject corpo = new JsonObject();
				corpo.addProperty("visibile", visibile);
				JsonObject r = chiama("POST", "/v1/corona", corpo);
				if (r != null && r.has("corona")) {
					miaCorona = r.get("corona").getAsBoolean();
				} else {
					miaCorona = prima;
				}
			} catch (Exception e) {
				miaCorona = prima;
				VoltixClient.LOG.info("Server Voltix: corona non cambiata");
			}
		});
	}

	public boolean collegato() {
		return token != null;
	}

	/** Esegue un lavoro nel thread della rete. */
	public void inBackground(Runnable lavoro) {
		lavoratore.execute(() -> {
			try {
				lavoro.run();
			} catch (Throwable t) {
				VoltixClient.LOG.warn("Server Voltix: " + t.getMessage());
			}
		});
	}

	/** Chiamato a ogni tick: prova ad accedere e manda la "presenza" ogni 2 minuti. */
	public void tick() {
		// Funzioni online spente (Opzioni > Generale, o dal launcher): niente server, e ci scolleghiamo.
		if (!VoltixClient.get().opzioni.generale.funzioniOnline.valore()) {
			token = null;
			return;
		}
		long ora = System.currentTimeMillis();
		if (token == null && !accessoInCorso && ora - ultimoTentativo > 5 * 60 * 1000) {
			ultimoTentativo = ora;
			accedi();
		} else if (token != null && ora - ultimaPresenza > OGNI_PRESENZA_MS) {
			ultimaPresenza = ora;
			inBackground(() -> {
				try {
					chiama("POST", "/v1/presenza", new JsonObject());
				} catch (IOException e) {
					// niente internet: riproviamo tra 2 minuti
				}
			});
		}
	}

	private void accedi() {
		accessoInCorso = true;
		inBackground(() -> {
			try {
				MinecraftClient mc = MinecraftClient.getInstance();
				GameProfile profilo = mc.getSession().getProfile();
				JsonObject richiesta = new JsonObject();
				richiesta.addProperty("nome", profilo.getName());
				if (modalitaProva()) {
					// SOLO per le prove in sviluppo, e SOLO con il server Voltix sul nostro computer:
					// il server locale crea un giocatore finto e ci dà subito un token.
					// Nel gioco di sviluppo l'account non ha un UUID: usiamo quello "offline"
					// che il gioco stesso dà a questo nome in giocatore singolo.
					java.util.UUID id = profilo.getId() != null ? profilo.getId()
							: java.util.UUID.nameUUIDFromBytes(("OfflinePlayer:" + profilo.getName()).getBytes(StandardCharsets.UTF_8));
					richiesta.addProperty("uuid", id.toString().replace("-", ""));
					richiesta.addProperty("developer", true); // nella prova sono un developer finto (per la corona)
					JsonObject r = chiama("POST", "/v1/prova/registra", richiesta);
					token = r.get("token").getAsString();
					mioUuid = r.get("uuid").getAsString();
				} else {
					JsonObject sfida = chiama("POST", "/v1/auth/inizia", richiesta);
					if (sfida == null || !sfida.has("serverId")) {
						return;
					}
					String serverId = sfida.get("serverId").getAsString();
					String uuid = profilo.getId().toString().replace("-", "");
					JsonObject risposta = null;
					try {
						// Passo 2 (dalla 2.0.3): firme di Mojang (vedi FirmeMojang). Il token va solo a Mojang.
						risposta = chiama("POST", "/v1/auth/verifica",
								FirmeMojang.provaIdentita(mc.getSession().getAccessToken(), uuid, profilo.getName(), serverId));
					} catch (Exception e) {
						VoltixClient.LOG.info("Server Voltix: firme non disponibili (" + e.getClass().getSimpleName() + ": " + e.getMessage() + "), provo il metodo vecchio");
					}
					if (risposta == null) {
						// Metodo vecchio: Minecraft dice a Mojang "sto entrando" e Voltix chiede a Mojang.
						mc.getSessionService().joinServer(profilo, mc.getSession().getAccessToken(), serverId);
						richiesta.addProperty("serverId", serverId);
						risposta = chiama("POST", "/v1/auth/verifica", richiesta);
					}
					if (risposta == null || !risposta.has("token")) {
						return;
					}
					token = risposta.get("token").getAsString();
					mioUuid = risposta.get("uuid").getAsString();
				}
				VoltixClient.LOG.info("Server Voltix: collegato");
				ultimaPresenza = System.currentTimeMillis();
				JsonObject cosmetici = chiama("GET", "/v1/cosmetici", null);
				if (cosmetici != null && cosmetici.has("scelti")) {
					JsonObject scelti = cosmetici.getAsJsonObject("scelti");
					mioLogo = !scelti.has("logo") || scelti.get("logo").getAsBoolean();
					mioMantello = scelti.has("mantello") && scelti.get("mantello").getAsBoolean();
				}
				miaCorona = leggiCorona(cosmetici);
			} catch (Exception e) {
				// Nessun account vero (es. sviluppo), niente internet o server spento: pazienza.
				VoltixClient.LOG.info("Server Voltix non disponibile: " + e.getClass().getSimpleName());
			} finally {
				accessoInCorso = false;
			}
		});
	}

	/**
	 * Chiede al server quali di questi giocatori usano VoltixClient.
	 * Restituisce l'oggetto "voltix" della risposta (uuid → {logo, mantello}), o null.
	 * Da chiamare SOLO dal thread della rete.
	 */
	public JsonObject controlla(Collection<String> uuids) throws IOException {
		if (token == null || uuids.isEmpty()) {
			return null;
		}
		JsonObject corpo = new JsonObject();
		JsonArray lista = new JsonArray();
		for (String u : uuids) {
			lista.add(new com.google.gson.JsonPrimitive(u));
		}
		corpo.add("uuids", lista);
		JsonObject risposta = chiama("POST", "/v1/utenti/controlla", corpo);
		return risposta != null && risposta.has("voltix") ? risposta.getAsJsonObject("voltix") : null;
	}

	/** Dalla risposta di /v1/cosmetici: "corona" è null (non developer), true o false. */
	static Boolean leggiCorona(JsonObject cosmetici) {
		if (cosmetici == null || !cosmetici.has("corona") || !cosmetici.get("corona").isJsonPrimitive()) {
			return null;
		}
		return cosmetici.get("corona").getAsBoolean();
	}

	/** Il file delle regole dei server (pubblico, non serve accedere). */
	public JsonObject regole() throws IOException {
		return chiama("GET", "/v1/regole", null);
	}

	/**
	 * Una richiesta HTTP al server Voltix. Restituisce il JSON della risposta,
	 * oppure null se il server risponde con un errore.
	 */
	private JsonObject chiama(String metodo, String percorso, JsonObject corpo) throws IOException {
		HttpURLConnection c = (HttpURLConnection) new URL(INDIRIZZO + percorso).openConnection();
		c.setRequestMethod(metodo);
		c.setConnectTimeout(ATTESA_MS);
		c.setReadTimeout(ATTESA_MS);
		c.setRequestProperty("Accept", "application/json");
		c.setRequestProperty("User-Agent", "VoltixClient-Mod/" + VoltixClient.VERSIONE);
		if (token != null) {
			c.setRequestProperty("Authorization", "Bearer " + token);
		}
		if (corpo != null) {
			c.setDoOutput(true);
			c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
			try (OutputStream out = c.getOutputStream()) {
				out.write(corpo.toString().getBytes(StandardCharsets.UTF_8));
			}
		}
		int stato = c.getResponseCode();
		if (stato == 401 && !percorso.startsWith("/v1/auth")) {
			token = null; // il biglietto è scaduto: al prossimo giro rifacciamo l'accesso
		}
		if (stato < 200 || stato >= 300) {
			return null;
		}
		try (InputStream in = c.getInputStream()) {
			ByteArrayOutputStream buffer = new ByteArrayOutputStream();
			byte[] pezzo = new byte[4096];
			int n;
			while ((n = in.read(pezzo)) > 0) {
				buffer.write(pezzo, 0, n);
			}
			JsonElement e = new JsonParser().parse(new String(buffer.toByteArray(), StandardCharsets.UTF_8));
			return e.isJsonObject() ? e.getAsJsonObject() : null;
		}
	}

	/** Modalità prova: solo se avviato con -Dvoltix.prova e con il server Voltix sul nostro PC. */
	public static boolean modalitaProva() {
		return !System.getProperty("voltix.prova", "").isEmpty()
				&& (INDIRIZZO.startsWith("http://127.0.0.1:") || INDIRIZZO.startsWith("http://localhost:"));
	}

	/** Per la prova automatica: registra un giocatore finto sul server locale. */
	public void registraFinto(String uuid, String nome, boolean developer) {
		if (!modalitaProva()) {
			return;
		}
		inBackground(() -> {
			try {
				JsonObject r = new JsonObject();
				r.addProperty("uuid", uuid);
				r.addProperty("nome", nome);
				r.addProperty("developer", developer);
				chiama("POST", "/v1/prova/registra", r);
			} catch (IOException e) {
				VoltixClient.LOG.warn("Prova: registrazione finta non riuscita");
			}
		});
	}

	public String mioUuid() {
		return mioUuid;
	}
}
