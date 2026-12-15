package com.voltixclient.gui.componenti;

import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.render.RenderBackend;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.util.Identifier;

/**
 * La testa della skin del giocatore, per la scheda in fondo alla barra laterale.
 * Carica la skin con lo stesso sistema del gioco (come le teste nei blocchi);
 * finché non arriva mostra la skin predefinita.
 */
public final class TestaGiocatore {
	private static Identifier skin = null;
	private static boolean richiesta = false;

	private TestaGiocatore() {
	}

	private static Identifier skin() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null && mc.player.getSkinId() != null) {
			return mc.player.getSkinId(); // in gioco la skin c'è già (ma appena entrati può mancare)
		}
		if (!richiesta) {
			richiesta = true;
			try {
				mc.getSkinProvider().loadProfileSkin(mc.getSession().getProfile(), (tipo, id, texture) -> {
					if (tipo == MinecraftProfileTexture.Type.SKIN) {
						skin = id;
					}
				}, false);
			} catch (RuntimeException e) {
				// Nessuna connessione o profilo senza skin: resta quella predefinita.
			}
		}
		return skin != null ? skin : DefaultSkinHelper.getTexture();
	}

	/** Disegna la testa (faccia + secondo strato) in un quadrato di lato 'lato'. */
	public static void disegna(RenderBackend r, double x, double y, double lato) {
		String risorsa = skin().toString();
		r.immagineParziale(risorsa, x, y, lato, lato, 8, 8, 8, 8, 64, 64, Colori.BIANCO);
		r.immagineParziale(risorsa, x, y, lato, lato, 40, 8, 8, 8, 64, 64, Colori.BIANCO);
	}

	public static String nome() {
		return MinecraftClient.getInstance().getSession().getUsername();
	}
}
