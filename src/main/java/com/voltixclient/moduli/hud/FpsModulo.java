package com.voltixclient.moduli.hud;

import com.voltixclient.core.modulo.ModuloTestoHud;
import net.minecraft.client.MinecraftClient;

import java.util.Collections;
import java.util.List;

/** Mostra i fotogrammi al secondo (FPS). */
public class FpsModulo extends ModuloTestoHud {
	public FpsModulo() {
		super("fps", true, 0.005, 0.01);
	}

	@Override
	protected List<String[]> righe(boolean anteprima) {
		return Collections.singletonList(new String[]{"FPS", String.valueOf(MinecraftClient.getCurrentFps())});
	}

	@Override
	public String icona() {
		return "fps";
	}
}
