package com.voltixclient.moduli.hud;

import com.voltixclient.core.Testi;
import com.voltixclient.core.modulo.ModuloTestoHud;
import net.minecraft.client.MinecraftClient;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Saturation: mostra la "saturazione" del cibo (quanto a lungo la fame resta piena).
 * Su Hypixel è bloccata dalle regole dei server, perché non è chiaro se sia ammessa.
 */
public class SaturazioneModulo extends ModuloTestoHud {
	public SaturazioneModulo() {
		super("saturazione", false, 0.58, 0.70);
	}

	@Override
	protected List<String[]> righe(boolean anteprima) {
		MinecraftClient mc = MinecraftClient.getInstance();
		float s = mc.player == null ? 5f : mc.player.getHungerManager().getSaturationLevel();
		return Collections.singletonList(new String[]{Testi.t("voltix.saturazione"), String.format(Locale.ROOT, "%.1f", s)});
	}

	@Override
	public String icona() {
		return "saturazione";
	}
}
