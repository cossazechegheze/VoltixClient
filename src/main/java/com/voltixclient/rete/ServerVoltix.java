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
 *  - Se il gioco è stato aperto dal launcher VoltixClient, il launcher ci passa la SUA sessione
 *    Voltix (variabile VOLTIX_SESSIONE, stesso account): siamo collegati subito.
 *  - Altrimenti (o se quella sessione è scaduta) facciamo l'accesso con le FIRME di Mojang
 *    (vedi FirmeMojang): chiediamo a Voltix una sfida casuale che vale una volta sola, la firmiamo
 *    con la chiave del certificato del giocatore e Voltix controlla le firme. Il token di
 *    Minecraft va SOLO a Mojang.
 * Il token Voltix lo teniamo solo in memoria, finché il gioco è aperto.
 * Se l'accesso non riesce, nel log c'è il passo e il motivo preciso ("Server Voltix: NON collegato...").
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
			// (dopo un errore nonCollegato() sposta ultimoTentativo per riprovare prima: 30 s, 1, 2, 5 min)
			ultimoTentativo = ora;
			accedi();
		} else if (token != null && ora - ultimaPresenza > OGNI_PRESENZA_MS) {
			ultimaPresenza = ora;
			inBackground(() -> {
				try {
					chiama("POST", "/v1/presenza", new JsonObject());
					// Rileggiamo anche i miei cosmetici: se li cambio dal launcher (es. "Mostra la mia
					// corona") col gioco aperto, il mio nametag si aggiorna entro 2 minuti.
					aggiornaMieiCosmetici(chiama("GET", "/v1/cosmetici", null));
				} catch (IOException e) {
					// niente internet: riproviamo tra 2 minuti
				}
			});
		}
	}

	/** Attese tra un tentativo di accesso e l'altro: 30 s, 1 min, 2 min, poi ogni 5 min. */
	private static final long[] ATTESE_MS = {30_000, 60_000, 120_000, 300_000};
	private volatile int tentativiFalliti = 0;
	/** Perché l'ultima chiamata al server Voltix non è andata (es. "HTTP 401 sfida_scaduta"). */
	private volatile String ultimoErrore = "";
	/** Il motivo per cui NON siamo collegati (per il log e per le prove), "" se collegati. */
	private volatile String motivoNonCollegato = "non ancora provato";

	public String motivoNonCollegato() {
		return collegato() ? "" : motivoNonCollegato;
	}

	/** Errore di un passo dell'accesso: il passo e il motivo finiscono nel log. */
	private static final class ErroreAccesso extends Exception {
		final String passo;

		ErroreAccesso(String passo, String motivo) {
			super(motivo);
			this.passo = passo;
		}
	}

	private void accedi() {
		accessoInCorso = true;
		inBackground(() -> {
			String passo = "inizio";
			try {
				MinecraftClient mc = MinecraftClient.getInstance();
				GameProfile profilo = mc.getSession().getProfile();
				JsonObject richiesta = new JsonObject();
				richiesta.addProperty("nome", profilo.getName());
				// 1) Il launcher ci ha passato la sua sessione Voltix (stesso account): la usiamo.
				String dalLauncher = System.getenv("VOLTIX_SESSIONE");
				if (dalLauncher != null && !dalLauncher.isEmpty() && profilo.getId() != null && !usataSessioneLauncher) {
					usataSessioneLauncher = true; // una volta sola: se non va, facciamo l'accesso da soli
					passo = "sessione_launcher";
					token = dalLauncher;
					mioUuid = profilo.getId().toString().replace("-", "");
					JsonObject cosmetici = chiama("GET", "/v1/cosmetici", null);
					if (cosmetici != null && token != null) {
						collegatoCon("sessione del launcher", cosmetici);
						return;
					}
					token = null;
					VoltixClient.LOG.info("Server Voltix: la sessione del launcher non vale più (" + ultimoErrore + "), faccio l'accesso da solo");
				}
				if (modalitaProva()) {
					// SOLO per le prove in sviluppo, e SOLO con il server Voltix sul nostro computer:
					// il server locale crea un giocatore finto e ci dà subito un token.
					// Nel gioco di sviluppo l'account non ha un UUID: usiamo quello "offline"
					// che il gioco stesso dà a questo nome in giocatore singolo.
					passo = "prova";
					java.util.UUID id = profilo.getId() != null ? profilo.getId()
							: java.util.UUID.nameUUIDFromBytes(("OfflinePlayer:" + profilo.getName()).getBytes(StandardCharsets.UTF_8));
					richiesta.addProperty("uuid", id.toString().replace("-", ""));
					richiesta.addProperty("developer", true); // nella prova sono un developer finto (per la corona)
					JsonObject r = chiama("POST", "/v1/prova/registra", richiesta);
					if (r == null || !r.has("token")) {
						throw new ErroreAccesso(passo, "registrazione di prova rifiutata (" + ultimoErrore + ")");
					}
					token = r.get("token").getAsString();
					mioUuid = r.get("uuid").getAsString();
				} else {
					if (profilo.getId() == null) {
						throw new ErroreAccesso(passo, "il gioco non ha l'UUID dell'account (sessione offline?)");
					}
					// 2) Accesso con le firme di Mojang (vedi FirmeMojang). Il token va solo a Mojang.
					// La sfida vale UNA volta: se un passo fallisce, il prossimo tentativo ne chiede una nuova.
					passo = "sfida";
					JsonObject sfida = chiama("POST", "/v1/auth/inizia", richiesta);
					if (sfida == null || !sfida.has("serverId")) {
						throw new ErroreAccesso(passo, "il server Voltix non ha dato la sfida (" + ultimoErrore + ")");
					}
					String serverId = sfida.get("serverId").getAsString();
					String uuid = profilo.getId().toString().replace("-", "");
					JsonObject prova;
					try {
						prova = FirmeMojang.provaIdentita(mc.getSession().getAccessToken(), uuid, profilo.getName(), serverId);
					} catch (FirmeMojang.ErroreMojang e) {
						throw new ErroreAccesso(e.passo, e.getMessage());
					} catch (Exception e) {
						throw new ErroreAccesso("firme_mojang", e.getClass().getSimpleName() + ": " + e.getMessage());
					}
					passo = "verifica";
					JsonObject risposta = chiama("POST", "/v1/auth/verifica", prova);
					if (risposta == null || !risposta.has("token")) {
						throw new ErroreAccesso(passo, "il server Voltix ha rifiutato le firme (" + ultimoErrore + ")");
					}
					token = risposta.get("token").getAsString();
					mioUuid = risposta.get("uuid").getAsString();
				}
				passo = "cosmetici";
				collegatoCon("firme di Mojang", chiama("GET", "/v1/cosmetici", null));
			} catch (ErroreAccesso e) {
				nonCollegato(e.passo, e.getMessage());
			} catch (IOException e) {
				nonCollegato(passo, "rete: " + e.getClass().getSimpleName() + (e.getMessage() != null ? " " + e.getMessage() : ""));
			} catch (Exception e) {
				nonCollegato(passo, e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : ""));
			} finally {
				accessoInCorso = false;
			}
		});
	}

	private volatile boolean usataSessioneLauncher = false;

	private void collegatoCon(String come, JsonObject cosmetici) {
		tentativiFalliti = 0;
		motivoNonCollegato = "";
		VoltixClient.LOG.info("Server Voltix: collegato (" + come + ")");
		ultimaPresenza = System.currentTimeMillis();
		aggiornaMieiCosmetici(cosmetici);
		VoltixClient.LOG.info("Server Voltix: logo " + (mioLogo ? "acceso" : "spento") + ", corona "
				+ (miaCorona == null ? "no (non developer)" : miaCorona ? "visibile" : "nascosta"));
	}

	private void aggiornaMieiCosmetici(JsonObject cosmetici) {
		if (cosmetici == null) {
			return;
		}
		if (cosmetici.has("scelti")) {
			JsonObject scelti = cosmetici.getAsJsonObject("scelti");
			mioLogo = !scelti.has("logo") || scelti.get("logo").getAsBoolean();
			mioMantello = scelti.has("mantello") && scelti.get("mantello").getAsBoolean();
		}
		miaCorona = leggiCorona(cosmetici);
	}

	private void nonCollegato(String passo, String motivo) {
		token = null;
		long attesa = ATTESE_MS[Math.min(tentativiFalliti, ATTESE_MS.length - 1)];
		tentativiFalliti++;
		motivoNonCollegato = "passo " + passo + ": " + motivo;
		// Nel log: passo e motivo precisi (mai token). Logo e corona NON ci sono finché non siamo collegati.
		VoltixClient.LOG.warn("Server Voltix: NON collegato, logo e corona non visibili. Passo \"" + passo + "\": " + motivo
				+ ". Riprovo tra " + (attesa / 1000) + " secondi.");
		ultimoTentativo = System.currentTimeMillis() - 5 * 60 * 1000 + attesa;
		inviaDiagnosi(passo, motivo);
	}

	/**
	 * Manda al server Voltix SOLO il passo che non è andato e un codice corto (es. "Mojang HTTP 401"):
	 * niente nome, niente UUID, niente token. Serve a capire i problemi che succedono sui PC dei giocatori.
	 */
	private void inviaDiagnosi(String passo, String motivo) {
		try {
			JsonObject d = new JsonObject();
			d.addProperty("passo", pulisci(passo, 30));
			d.addProperty("motivo", pulisci(motivo, 80));
			d.addProperty("versione", VoltixClient.VERSIONE);
			d.addProperty("java", pulisci(System.getProperty("java.version", "?"), 20));
			chiama("POST", "/v1/diagnosi", d); // qui token è null: la diagnosi è anonima
		} catch (Exception ignorato) {
			// la diagnosi è facoltativa
		}
	}

	/** Tiene solo lettere, numeri e pochi simboli (niente nomi o percorsi lunghi). */
	static String pulisci(String s, int max) {
		String p = s == null ? "" : s.replaceAll("[^A-Za-z0-9 _:.()/-]", "").replaceAll("[A-Za-z]:/Users/[^ ]*", "<percorso>");
		return p.length() > max ? p.substring(0, max) : p;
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
			ultimoErrore = "HTTP " + stato + leggiErrore(c);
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

	/** Dal corpo di un errore del server prende "errore" e "dettaglio" (es. " sfida_non_valida/sfida_scaduta"). */
	private static String leggiErrore(HttpURLConnection c) {
		try (InputStream in = c.getErrorStream()) {
			if (in == null) {
				return "";
			}
			ByteArrayOutputStream buffer = new ByteArrayOutputStream();
			byte[] pezzo = new byte[2048];
			int n;
			while ((n = in.read(pezzo)) > 0 && buffer.size() < 8192) {
				buffer.write(pezzo, 0, n);
			}
			JsonObject o = new JsonParser().parse(new String(buffer.toByteArray(), StandardCharsets.UTF_8)).getAsJsonObject();
			String r = o.has("errore") ? " " + o.get("errore").getAsString() : "";
			if (o.has("dettaglio") && o.get("dettaglio").isJsonPrimitive()) {
				r += "/" + o.get("dettaglio").getAsString();
			}
			return pulisci(r, 80);
		} catch (Exception e) {
			return "";
		}
	}

	/** Modalità prova: solo se avviato con -Dvoltix.prova e con il server Voltix sul nostro PC. */
	public static boolean modalitaProva() {
		return (!System.getProperty("voltix.prova", "").isEmpty() || !System.getProperty("voltix.osserva", "").isEmpty())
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
