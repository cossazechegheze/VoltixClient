package com.voltixclient.moduli.hud;

import com.voltixclient.core.Testi;
import com.voltixclient.core.modulo.ModuloTestoHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;

import java.util.Collections;
import java.util.List;

/** Server Address HUD: l'indirizzo del server in cui stai giocando. */
public class IndirizzoServerModulo extends ModuloTestoHud {
	public IndirizzoServerModulo() {
		super("indirizzo_server", false, 0.90, 0.15);
	}

	@Override
	protected List<String[]> righe(boolean anteprima) {
		MinecraftClient mc = MinecraftClient.getInstance();
		ServerInfo server = mc.getCurrentServerEntry();
		String testo;
		if (server != null) {
			testo = server.address;
		} else if (mc.isInSingleplayer()) {
			testo = Testi.t("voltix.server.singolo");
		} else {
			testo = anteprima ? "mc.esempio.net" : "-";
		}
		return Collections.singletonList(new String[]{Testi.t("voltix.server"), testo});
	}

	@Override
	public String icona() {
		return "server";
	}
}
