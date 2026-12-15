package com.voltixclient.gui.componenti;

import com.voltixclient.VoltixClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.util.Identifier;

/** Il "clic" dei pulsanti, lo stesso dei menu di Minecraft. */
public final class Suoni {
	private static final Identifier CLIC = new Identifier("gui.button.press");

	private Suoni() {
	}

	public static void clic() {
		VoltixClient v = VoltixClient.get();
		if (v != null && v.opzioni.preferenze.suoni.attiva()) {
			MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(CLIC, 1.0F));
		}
	}
}
