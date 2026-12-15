package com.voltixclient.moduli.hud;

import com.voltixclient.core.modulo.ModuloTestoHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;

import java.util.Collections;
import java.util.List;

/** Mostra la latenza (ping) verso il server, in millisecondi. */
public class PingModulo extends ModuloTestoHud {
	public PingModulo() {
		super("ping", true, 0.005, 0.14);
	}

	private static String ping() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || mc.getNetworkHandler() == null) {
			return "-";
		}
		if (mc.isInSingleplayer()) {
			return "0 ms"; // in giocatore singolo il "server" è sul tuo PC
		}
		PlayerListEntry voce = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
		return voce == null ? "-" : voce.getLatency() + " ms";
	}

	@Override
	protected List<String[]> righe(boolean anteprima) {
		return Collections.singletonList(new String[]{"Ping", ping()});
	}

	@Override
	public String icona() {
		return "ping";
	}
}
