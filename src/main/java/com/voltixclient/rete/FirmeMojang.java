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

	/** Prepara il corpo di /v1/auth/verifica. Lancia IOException se Mojang non risponde come previsto. */
	static JsonObject provaIdentita(String tokenMinecraft, String uuid, String nome, String serverId) throws Exception {
		JsonObject cert = http("POST", "https://api.minecraftservices.com/player/certificates", tokenMinecraft);
		JsonObject coppia = cert.getAsJsonObject("keyPair");
		byte[] privataDer = daPem(coppia.get("privateKey").getAsString());
		byte[] pubblicaDer = daPem(coppia.get("publicKey").getAsString());
		// Mojang scrive "RSA PRIVATE KEY" ma il contenuto è PKCS#8.
		PrivateKey privata = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(privataDer));
		long scadenza = Instant.parse(cert.get("expiresAt").getAsString()).toEpochMilli();

		Signature firma = Signature.getInstance("SHA256withRSA");
		firma.initSign(privata);
		firma.update(("voltix-accesso:" + serverId + ":" + uuid).getBytes(StandardCharsets.UTF_8));
		String firmaSfida = Base64.getEncoder().encodeToString(firma.sign());

		JsonObject profilo = http("GET", "https://sessionserver.mojang.com/session/minecraft/profile/" + uuid + "?unsigned=false", null);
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
			throw new IOException("profilo Mojang senza firma");
		}

		JsonObject corpo = new JsonObject();
		corpo.addProperty("nome", nome);
		corpo.addProperty("serverId", serverId);
		corpo.addProperty("uuid", uuid);
		corpo.addProperty("chiavePubblica", Base64.getEncoder().encodeToString(pubblicaDer));
		corpo.addProperty("scadenzaChiave", scadenza);
		corpo.addProperty("firmaMojang", cert.get("publicKeySignatureV2").getAsString());
		corpo.addProperty("firmaSfida", firmaSfida);
		corpo.add("textures", textures);
		return corpo;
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

	private static JsonObject http(String metodo, String indirizzo, String token) throws IOException {
		HttpURLConnection c = (HttpURLConnection) new URL(indirizzo).openConnection();
		c.setRequestMethod(metodo);
		c.setConnectTimeout(ATTESA_MS);
		c.setReadTimeout(ATTESA_MS);
		c.setRequestProperty("Accept", "application/json");
		if (token != null) {
			c.setRequestProperty("Authorization", "Bearer " + token);
		}
		if ("POST".equals(metodo)) {
			c.setDoOutput(true);
			c.setFixedLengthStreamingMode(0);
			try (OutputStream out = c.getOutputStream()) {
				out.flush();
			}
		}
		int stato = c.getResponseCode();
		if (stato != 200) {
			// Nel log va solo il codice HTTP, mai il token.
			throw new IOException("Mojang HTTP " + stato + " (" + (token != null ? "certificato" : "profilo") + ")");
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
