package com.voltixclient.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.voltixclient.VoltixClient;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.moduli.visuali.EvidenziazioneModulo;
import net.minecraft.client.render.WorldRenderer;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Evidenziazione blocco: il gioco disegna il contorno del blocco guardato in
 * nero trasparente con spessore 2. Noi sostituiamo colore e spessore.
 */
@Mixin(WorldRenderer.class)
public class WorldRendererMixin {
	private static EvidenziazioneModulo voltix$modulo() {
		VoltixClient v = VoltixClient.get();
		EvidenziazioneModulo m = v == null ? null : v.moduli.get(EvidenziazioneModulo.class);
		return m != null && m.attivo() ? m : null;
	}

	@Redirect(method = "drawBlockOutline", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;color(FFFF)V"))
	private void voltix$colore(float r, float g, float b, float a) {
		EvidenziazioneModulo m = voltix$modulo();
		if (m == null) {
			GlStateManager.color(r, g, b, a);
		} else {
			int c = m.colore();
			GlStateManager.color(Colori.rosso(c) / 255f, Colori.verde(c) / 255f, Colori.blu(c) / 255f, Colori.alfa(c) / 255f);
		}
	}

	@Redirect(method = "drawBlockOutline", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glLineWidth(F)V", remap = false))
	private void voltix$spessore(float spessore) {
		EvidenziazioneModulo m = voltix$modulo();
		GL11.glLineWidth(m == null ? spessore : m.spessore());
	}
}
