package com.voltixclient.core.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.impostazioni.GruppoImpostazioni;
import com.voltixclient.core.modulo.GestoreModuli;
import com.voltixclient.core.modulo.Modulo;
import com.voltixclient.core.modulo.ModuloHud;
import com.voltixclient.core.tasti.Tasti;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Salva e carica tutto in config/voltixclient.json (e i profili in
 * config/voltixclient/profili/<nome>.json), usando la libreria Gson.
 *
 * Se il file è rovinato non facciamo crashare il gioco: lo rinominiamo in
 * voltixclient.json.rovinato e ripartiamo dai valori predefiniti.
 */
public class GestoreConfig {
	private static final Logger LOG = LogManager.getLogger("VoltixClient");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final int VERSIONE_FORMATO = 1;

	private final File fileConfig;
	private final File cartellaProfili;
	private final GestoreModuli moduli;
	private final Tasti tasti;
	private final Opzioni opzioni;

	public GestoreConfig(File cartellaConfig, GestoreModuli moduli, Tasti tasti, Opzioni opzioni) {
		this.fileConfig = new File(cartellaConfig, "voltixclient.json");
		this.cartellaProfili = new File(cartellaConfig, "voltixclient" + File.separator + "profili");
		this.moduli = moduli;
		this.tasti = tasti;
		this.opzioni = opzioni;
	}

	// ------------------------------------------------------------------
	// Config principale
	// ------------------------------------------------------------------

	public void salva() {
		scrivi(fileConfig, creaJson());
	}

	public void carica() {
		if (!fileConfig.exists()) {
			LOG.info("Nessuna configurazione: uso i valori predefiniti");
			return;
		}
		JsonObject json = leggi(fileConfig);
		if (json == null) {
			// File rovinato: lo mettiamo da parte e ripartiamo da zero.
			try {
				File rovinato = new File(fileConfig.getPath() + ".rovinato");
				Files.move(fileConfig.toPath(), rovinato.toPath(), StandardCopyOption.REPLACE_EXISTING);
				LOG.warn("voltixclient.json era rovinato: salvato come " + rovinato.getName());
			} catch (IOException e) {
				LOG.warn("Impossibile rinominare il file rovinato", e);
			}
			return;
		}
		applicaJson(json);
	}

	// ------------------------------------------------------------------
	// Profili (salva/carica configurazioni con un nome)
	// ------------------------------------------------------------------

	public List<String> elencoProfili() {
		List<String> nomi = new ArrayList<>();
		File[] file = cartellaProfili.listFiles((cartella, nome) -> nome.endsWith(".json"));
		if (file != null) {
			for (File f : file) {
				nomi.add(f.getName().substring(0, f.getName().length() - 5));
			}
		}
		Collections.sort(nomi, String.CASE_INSENSITIVE_ORDER);
		return nomi;
	}

	/** Toglie dal nome i caratteri che Windows non accetta nei nomi dei file. */
	public static String nomeSicuro(String nome) {
		String pulito = nome.replaceAll("[^A-Za-z0-9 _\\-àèéìòù]", "").trim();
		return pulito.length() > 32 ? pulito.substring(0, 32) : pulito;
	}

	public boolean salvaProfilo(String nome) {
		String sicuro = nomeSicuro(nome);
		if (sicuro.isEmpty()) {
			return false;
		}
		return scrivi(new File(cartellaProfili, sicuro + ".json"), creaJson());
	}

	public boolean caricaProfilo(String nome) {
		JsonObject json = leggi(new File(cartellaProfili, nomeSicuro(nome) + ".json"));
		if (json == null) {
			return false;
		}
		applicaJson(json);
		salva();
		return true;
	}

	public boolean eliminaProfilo(String nome) {
		return new File(cartellaProfili, nomeSicuro(nome) + ".json").delete();
	}

	// ------------------------------------------------------------------
	// Da oggetti a JSON e ritorno
	// ------------------------------------------------------------------

	private JsonObject creaJson() {
		JsonObject radice = new JsonObject();
		radice.addProperty("versione", VERSIONE_FORMATO);

		JsonObject jsonModuli = new JsonObject();
		for (Modulo m : moduli.tutti()) {
			JsonObject jm = new JsonObject();
			jm.addProperty("attivo", m.attivoScelto());
			jm.addProperty("preferito", m.preferito());
			if (m instanceof ModuloHud) {
				jm.addProperty("x", ((ModuloHud) m).posX());
				jm.addProperty("y", ((ModuloHud) m).posY());
			}
			jm.add("impostazioni", m.salvaImpostazioni());
			jsonModuli.add(m.id(), jm);
		}
		radice.add("moduli", jsonModuli);
		radice.add("tasti", tasti.salva());

		JsonObject jsonOpzioni = new JsonObject();
		for (GruppoImpostazioni g : opzioni.gruppi()) {
			jsonOpzioni.add(g.id(), g.salvaImpostazioni());
		}
		radice.add("opzioni", jsonOpzioni);
		return radice;
	}

	private void applicaJson(JsonObject radice) {
		// Ogni parte è protetta: un dato sbagliato non deve rovinare tutto il resto.
		JsonObject jsonModuli = oggetto(radice, "moduli");
		for (Modulo m : moduli.tutti()) {
			JsonObject jm = oggetto(jsonModuli, m.id());
			if (jm == null) {
				continue;
			}
			try {
				if (jm.has("attivo")) {
					m.impostaAttivo(jm.get("attivo").getAsBoolean());
				}
				if (jm.has("preferito")) {
					m.impostaPreferito(jm.get("preferito").getAsBoolean());
				}
				if (m instanceof ModuloHud && jm.has("x") && jm.has("y")) {
					((ModuloHud) m).impostaPosizione(jm.get("x").getAsDouble(), jm.get("y").getAsDouble());
				}
				m.caricaImpostazioni(oggetto(jm, "impostazioni"));
			} catch (RuntimeException e) {
				LOG.warn("Impostazioni del modulo " + m.id() + " non valide: le ignoro", e);
			}
		}
		tasti.carica(oggetto(radice, "tasti"));

		JsonObject jsonOpzioni = oggetto(radice, "opzioni");
		for (GruppoImpostazioni g : opzioni.gruppi()) {
			g.caricaImpostazioni(oggetto(jsonOpzioni, g.id()));
		}
		Colori.impostaAccento(opzioni.tema.accento.colore());
	}

	private static JsonObject oggetto(JsonObject padre, String nome) {
		if (padre == null || !padre.has(nome)) {
			return null;
		}
		JsonElement e = padre.get(nome);
		return e.isJsonObject() ? e.getAsJsonObject() : null;
	}

	private static JsonObject leggi(File file) {
		try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
			JsonElement e = new JsonParser().parse(reader);
			return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
		} catch (IOException | RuntimeException e) {
			LOG.warn("Impossibile leggere " + file.getName(), e);
			return null;
		}
	}

	private static boolean scrivi(File file, JsonObject json) {
		try {
			File cartella = file.getParentFile();
			if (cartella != null && !cartella.exists() && !cartella.mkdirs()) {
				throw new IOException("Impossibile creare la cartella " + cartella);
			}
			// Scriviamo prima su un file temporaneo e poi lo rinominiamo:
			// così se il gioco si chiude a metà, il vecchio file resta intatto.
			File temporaneo = new File(file.getPath() + ".tmp");
			try (Writer writer = Files.newBufferedWriter(temporaneo.toPath(), StandardCharsets.UTF_8)) {
				GSON.toJson(json, writer);
			}
			Files.move(temporaneo.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
			return true;
		} catch (IOException | RuntimeException e) {
			LOG.warn("Impossibile salvare " + file.getName(), e);
			return false;
		}
	}
}
