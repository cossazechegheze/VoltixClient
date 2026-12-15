package com.voltixclient.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.voltixclient.VoltixClient;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.moduli.visuali.ColoreIncantesimoModulo;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Glint Color anche sull'armatura indossata. */
@Mixin(ArmorFeatureRenderer.class)
public class ArmorFeatureRendererMixin {
	@Redirect(method = "renderGlint", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;color(FFFF)V", ordinal = 1))
	private void voltix$colore(float r, float g, float b, float a) {
		VoltixClient v = VoltixClient.get();
		ColoreIncantesimoModulo m = v == null ? null : v.moduli.get(ColoreIncantesimoModulo.class);
		if (m == null || !m.attivo()) {
			GlStateManager.color(r, g, b, a);
			return;
		}
		int c = m.colore();
		// Il gioco usa colori "scuri" (moltiplicati per 0,76) perché il luccichio si somma: facciamo uguale.
		float h = 0.76f;
		GlStateManager.color(Colori.rosso(c) / 255f * h, Colori.verde(c) / 255f * h, Colori.blu(c) / 255f * h, a);
	}
}
