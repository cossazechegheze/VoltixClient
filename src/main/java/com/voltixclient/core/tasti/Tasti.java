package com.voltixclient.core.tasti;

import com.google.gson.JsonObject;

/**
 * I tasti di VoltixClient. I numeri sono i codici dei tasti di LWJGL 2
 * (la libreria che Minecraft 1.8.9 usa per tastiera e mouse).
 */
public class Tasti {
	public static final int SHIFT_DESTRO = 54;
	public static final int H = 35;
	public static final int C = 46;
	public static final int ALT_SINISTRO = 56;
	public static final int B = 48;

	public int menu = SHIFT_DESTRO;
	public int nascondiHud = H;
	public int zoom = C;
	/** Tieni premuto per guardarti intorno (Freelook). */
	public int freelook = ALT_SINISTRO;
	/** Aggiunge un waypoint dove sei. */
	public int waypoint = B;

	public void ripristina() {
		menu = SHIFT_DESTRO;
		nascondiHud = H;
		zoom = C;
		freelook = ALT_SINISTRO;
		waypoint = B;
	}

	public JsonObject salva() {
		JsonObject json = new JsonObject();
		json.addProperty("menu", menu);
		json.addProperty("nascondiHud", nascondiHud);
		json.addProperty("zoom", zoom);
		json.addProperty("freelook", freelook);
		json.addProperty("waypoint", waypoint);
		return json;
	}

	public void carica(JsonObject json) {
		if (json == null) {
			return;
		}
		menu = leggi(json, "menu", menu);
		nascondiHud = leggi(json, "nascondiHud", nascondiHud);
		zoom = leggi(json, "zoom", zoom);
		freelook = leggi(json, "freelook", freelook);
		waypoint = leggi(json, "waypoint", waypoint);
		if (menu <= 0) {
			menu = SHIFT_DESTRO; // il menu deve sempre avere un tasto, se no non si apre più!
		}
	}

	private static int leggi(JsonObject json, String nome, int attuale) {
		try {
			if (!json.has(nome)) {
				return attuale;
			}
			int codice = json.get(nome).getAsInt();
			// Un codice fuori dalla tastiera (salvato dalle versioni vecchie) farebbe chiudere il gioco
			// con Keyboard.isKeyDown: in quel caso teniamo il tasto di base.
			return codice >= 0 && codice < 256 ? codice : attuale;
		} catch (RuntimeException e) {
			return attuale;
		}
	}
}
