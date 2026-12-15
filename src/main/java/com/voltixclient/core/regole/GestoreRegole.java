package com.voltixclient.core.regole;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.voltixclient.VoltixClient;
import com.voltixclient.core.modulo.GestoreModuli;
import com.voltixclient.core.modulo.Modulo;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Le "regole dei server": quali mod sono vietate su quali server.
 *
 * Esempio: su Hypixel (hypixel.net e tutti i sottodomini, come mc.hypixel.net)
 * il Freelook è vietato. Quando entri, il modulo si spegne da solo, nel menu
 * appare grigio con il lucchetto, e quando esci si riaccende.
 *
 * Da dove arrivano le regole:
 *  1. una copia dentro la mod (assets/voltixclient/regole.json), sempre presente;
 *  2. la versione aggiornata scaricata dal server Voltix all'avvio
 *     (salvata in config/voltixclient/regole.json per la prossima volta).
 */
public final class GestoreRegole {
	/** Una regola: un elenco di domini e le mod vietate lì. */
	private static final class Regola {
		final String nome;
		final List<String> domini = new ArrayList<>();
		final Set<String> bloccate = new HashSet<>();

		Regola(String nome) {
			this.nome = nome;
		}
	}

	private final GestoreModuli moduli;
	private final File fileCache;
	private volatile List<Regola> regole = Collections.emptyList();
	/** Il server in cui siamo adesso ("" = nessuno o giocatore singolo). */
	private String serverAttuale = "";
	private String nomeRegolaAttuale = null;
	/** Vero quando sono arrivate regole nuove e bisogna ricontrollare. */
	private volatile boolean ricalcola = true;

	public GestoreRegole(GestoreModuli moduli, File cartellaConfig) {
		this.moduli = moduli;
		this.fileCache = new File(cartellaConfig, "voltixclient" + File.separator + "regole.json");
	}

	/** All'avvio: carica la copia salvata (o quella di riserva) e poi chiede quella nuova al server. */
	public void carica() {
		JsonObject salvate = leggiFile();
		if (salvate == null || !applicaJson(salvate)) {
			applicaJson(leggiRiserva());
		}
		VoltixClient.get().server.inBackground(() -> {
			try {
				JsonObject nuove = VoltixClient.get().server.regole();
				if (nuove != null && applicaJson(nuove)) {
					salvaFile(nuove);
					VoltixClient.LOG.info("Regole dei server aggiornate dal server Voltix");
				}
			} catch (Exception e) {
				VoltixClient.LOG.info("Regole dei server: uso la copia locale");
			}
		});
	}

	/**
	 * Chiamato a ogni tick con l'indirizzo del server attuale ("" se non siamo in un server).
	 * Se è cambiato, blocchiamo o sblocchiamo i moduli.
	 */
	public void aggiorna(String indirizzo) {
		String host = soloHost(indirizzo);
		if (host.equals(serverAttuale) && !ricalcola) {
			return;
		}
		ricalcola = false;
		serverAttuale = host;
		Regola r = trova(host);
		nomeRegolaAttuale = r == null ? null : r.nome;
		for (Modulo m : moduli.tutti()) {
			boolean prima = m.bloccato();
			boolean ora = r != null && r.bloccate.contains(m.id());
			m.impostaBloccato(ora);
			if (ora && !prima && m.attivoScelto()) {
				VoltixClient.get().messaggio("voltix.regole.spenta", m.nome());
			}
		}
	}

	/** Il nome del server con regole speciali in cui siamo (es. "Hypixel"), oppure null. */
	public String nomeServerConRegole() {
		return nomeRegolaAttuale;
	}

	/** "mc.hypixel.net:25565" → "mc.hypixel.net" (minuscolo, senza porta e senza punto finale). */
	static String soloHost(String indirizzo) {
		if (indirizzo == null) {
			return "";
		}
		String h = indirizzo.trim().toLowerCase(Locale.ROOT);
		if (h.startsWith("[")) { // indirizzo IPv6 tra parentesi quadre
			int fine = h.indexOf(']');
			return fine > 0 ? h.substring(1, fine) : h;
		}
		int duePunti = h.indexOf(':');
		if (duePunti >= 0) {
			h = h.substring(0, duePunti);
		}
		while (h.endsWith(".")) {
			h = h.substring(0, h.length() - 1);
		}
		return h;
	}

	/** Un dominio vale anche per i sottodomini: "mc.hypixel.net" corrisponde a "hypixel.net". */
	private Regola trova(String host) {
		if (host.isEmpty()) {
			return null;
		}
		for (Regola r : regole) {
			for (String d : r.domini) {
				if (host.equals(d) || host.endsWith("." + d)) {
					return r;
				}
			}
		}
		return null;
	}

	private boolean applicaJson(JsonObject json) {
		if (json == null || !json.has("server") || !json.get("server").isJsonArray()) {
			return false;
		}
		List<Regola> nuove = new ArrayList<>();
		for (JsonElement e : json.getAsJsonArray("server")) {
			if (!e.isJsonObject()) {
				continue;
			}
			JsonObject o = e.getAsJsonObject();
			Regola r = new Regola(o.has("nome") ? o.get("nome").getAsString() : "?");
			for (JsonElement d : lista(o, "domini")) {
				r.domini.add(soloHost(d.getAsString()));
			}
			for (JsonElement b : lista(o, "bloccate")) {
				r.bloccate.add(b.getAsString());
			}
			nuove.add(r);
		}
		// Sicurezza: Freelook su Hypixel resta SEMPRE vietato, anche se un file sbagliato dicesse il contrario.
		boolean hypixel = false;
		for (Regola r : nuove) {
			if (r.domini.contains("hypixel.net")) {
				r.bloccate.add("freelook");
				hypixel = true;
			}
		}
		if (!hypixel) {
			Regola r = new Regola("Hypixel");
			r.domini.add("hypixel.net");
			r.bloccate.add("freelook");
			nuove.add(r);
		}
		regole = nuove;
		ricalcola = true; // al prossimo aggiorna() ricontrolliamo il server attuale
		return true;
	}

	private static JsonArray lista(JsonObject o, String nome) {
		return o.has(nome) && o.get(nome).isJsonArray() ? o.getAsJsonArray(nome) : new JsonArray();
	}

	private static JsonObject leggiRiserva() {
		try (InputStream in = GestoreRegole.class.getResourceAsStream("/assets/voltixclient/regole.json")) {
			if (in == null) {
				return null;
			}
			try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
				return new JsonParser().parse(r).getAsJsonObject();
			}
		} catch (Exception e) {
			VoltixClient.LOG.warn("Regole di riserva illeggibili", e);
			return null;
		}
	}

	private JsonObject leggiFile() {
		if (!fileCache.exists()) {
			return null;
		}
		try (Reader r = Files.newBufferedReader(fileCache.toPath(), StandardCharsets.UTF_8)) {
			return new JsonParser().parse(r).getAsJsonObject();
		} catch (Exception e) {
			return null;
		}
	}

	private void salvaFile(JsonObject json) {
		try {
			fileCache.getParentFile().mkdirs();
			try (Writer w = Files.newBufferedWriter(fileCache.toPath(), StandardCharsets.UTF_8)) {
				w.write(json.toString());
			}
		} catch (Exception e) {
			VoltixClient.LOG.warn("Impossibile salvare le regole dei server");
		}
	}
}
