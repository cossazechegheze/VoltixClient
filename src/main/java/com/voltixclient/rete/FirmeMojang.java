package com.voltixclient.rete;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Base64;

/**
 * Accesso a Voltix con le FIRME di Mojang (dalla 2.0.3), come fa il launcher.
 * Perché: i server di Mojang rispondono 403 alle richieste dei server Cloudflare, quindi il server
 * Voltix non può più chiedere a Mojang "hasJoined". Al suo posto:
 *  1) chiediamo a Mojang il "certificato del giocatore" (il token va SOLO a Mojang);
 *  2) firmiamo la sfida di Voltix con la chiave privata, che resta qui in memoria;
 *  3) mandiamo a Voltix solo la chiave pubblica, le firme e il profilo pubblico firmato da Mojang.
 * Nessun token arriva al server Voltix.
 */
final class FirmeMojang {
	private static final int ATTESA_MS = 10_000;

	private FirmeMojang() {
	}

	/** Un passo con Mojang non è andato: "passo" dice quale (certificato, chiavi, profilo...). */
	static final class ErroreMojang extends IOException {
		final String passo;

		ErroreMojang(String passo, String motivo) {
			super(motivo);
			this.passo = passo;
		}
	}

	/** Prepara il corpo di /v1/auth/verifica. Lancia IOException se Mojang non risponde come previsto. */
	static JsonObject provaIdentita(String tokenMinecraft, String uuid, String nome, String serverId) throws Exception {
		if (tokenMinecraft == null || tokenMinecraft.length() < 20) {
			throw new ErroreMojang("certificato", "il gioco non ha un token Minecraft valido (avviato senza account Microsoft?)");
		}
		JsonObject cert = http("POST", "https://api.minecraftservices.com/player/certificates", tokenMinecraft, "certificato");
		byte[] pubblicaDer;
		PrivateKey privata;
		long scadenza;
		String firmaMojang;
		try {
			JsonObject coppia = cert.getAsJsonObject("keyPair");
			byte[] privataDer = daPem(coppia.get("privateKey").getAsString());
			pubblicaDer = daPem(coppia.get("publicKey").getAsString());
			// Mojang scrive "RSA PRIVATE KEY" ma il contenuto è PKCS#8.
			privata = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(privataDer));
			scadenza = leggiData(cert.get("expiresAt").getAsString());
			firmaMojang = cert.get("publicKeySignatureV2").getAsString();
		} catch (RuntimeException | java.security.GeneralSecurityException e) {
			throw new ErroreMojang("chiavi", "certificato di Mojang non leggibile: " + e.getClass().getSimpleName());
		}

		String firmaSfida;
		try {
			Signature firma = Signature.getInstance("SHA256withRSA");
			firma.initSign(privata);
			firma.update(("voltix-accesso:" + serverId + ":" + uuid).getBytes(StandardCharsets.UTF_8));
			firmaSfida = Base64.getEncoder().encodeToString(firma.sign());
		} catch (java.security.GeneralSecurityException e) {
			throw new ErroreMojang("firma_sfida", "non riesco a firmare la sfida: " + e.getClass().getSimpleName());
		}

		JsonObject profilo = http("GET", "https://sessionserver.mojang.com/session/minecraft/profile/" + uuid + "?unsigned=false", null, "profilo");
		JsonObject textures = null;
		JsonArray proprieta = profilo.getAsJsonArray("properties");
		for (JsonElement p : proprieta) {
			JsonObject o = p.getAsJsonObject();
			if ("textures".equals(o.get("name").getAsString()) && o.has("signature")) {
				textures = new JsonObject();
				textures.addProperty("valore", o.get("value").getAsString());
				textures.addProperty("firma", o.get("signature").getAsString());
			}
		}
		if (textures == null) {
			throw new ErroreMojang("profilo", "il profilo di Mojang non ha la skin firmata");
		}

		JsonObject corpo = new JsonObject();
		corpo.addProperty("nome", nome);
		corpo.addProperty("serverId", serverId);
		corpo.addProperty("uuid", uuid);
		corpo.addProperty("chiavePubblica", Base64.getEncoder().encodeToString(pubblicaDer));
		corpo.addProperty("scadenzaChiave", scadenza);
		corpo.addProperty("firmaMojang", firmaMojang);
		corpo.addProperty("firmaSfida", firmaSfida);
		corpo.add("textures", textures);
		return corpo;
	}

	/** "2026-12-18T10:00:00.123456Z" oppure con l'ora "+01:00": Java 8 da solo capisce solo la Z. */
	static long leggiData(String testo) {
		try {
			return Instant.parse(testo).toEpochMilli();
		} catch (RuntimeException e) {
			return OffsetDateTime.parse(testo).toInstant().toEpochMilli();
		}
	}

	private static byte[] daPem(String pem) {
		StringBuilder b = new StringBuilder();
		for (String riga : pem.replace("\r", "").split("\n")) {
			if (!riga.startsWith("-----")) {
				b.append(riga.trim());
			}
		}
		return Base64.getDecoder().decode(b.toString());
	}

	private static JsonObject http(String metodo, String indirizzo, String token, String passo) throws IOException {
		int stato;
		HttpURLConnection c;
		try {
			c = (HttpURLConnection) new URL(indirizzo).openConnection();
			c.setRequestMethod(metodo);
			c.setConnectTimeout(ATTESA_MS);
			c.setReadTimeout(ATTESA_MS);
			c.setRequestProperty("Accept", "application/json");
			if (token != null) {
				c.setRequestProperty("Authorization", "Bearer " + token);
			}
			if ("POST".equals(metodo)) {
				// Come la libreria ufficiale di Mojang (authlib): corpo vuoto ma dichiarato JSON.
				// Senza, Java manda "application/x-www-form-urlencoded".
				c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
				c.setDoOutput(true);
				c.setFixedLengthStreamingMode(0);
				try (OutputStream out = c.getOutputStream()) {
					out.flush();
				}
			}
			stato = c.getResponseCode();
		} catch (IOException e) {
			throw new ErroreMojang(passo, "Mojang non raggiungibile: " + e.getClass().getSimpleName());
		}
		if (stato == 429 && "profilo".equals(passo)) {
			throw new ErroreMojang(passo, "Mojang HTTP 429 (troppe richieste, riprovo più tardi)");
		}
		if (stato != 200) {
			// Nel log va solo il codice HTTP, mai il token.
			throw new ErroreMojang(passo, "Mojang HTTP " + stato + (stato == 401 ? " (token di Minecraft non accettato)" : ""));
		}
		try (InputStream in = c.getInputStream()) {
			ByteArrayOutputStream buffer = new ByteArrayOutputStream();
			byte[] pezzo = new byte[4096];
			int n;
			while ((n = in.read(pezzo)) > 0) {
				buffer.write(pezzo, 0, n);
			}
			return new JsonParser().parse(new String(buffer.toByteArray(), StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}
}
