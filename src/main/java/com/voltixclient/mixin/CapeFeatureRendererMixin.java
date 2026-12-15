package com.voltixclient.mixin;

import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.visuali.MantelliPesantiModulo;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.feature.CapeFeatureRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Mantelli:
 *  - il mantello Voltix originale per chi lo ha scelto (e non ha già un mantello vero);
 *  - Heavy Capes: il mantello si muove meno, come se fosse più pesante.
 *
 * Nota: nei nomi Yarn di 1.8.9 "getSkinId()" del giocatore restituisce in
 * realtà la texture del MANTELLO (i nomi sono scambiati).
 */
@Mixin(CapeFeatureRenderer.class)
public class CapeFeatureRendererMixin {
	@Unique
	private static final Identifier VOLTIX$MANTELLO = new Identifier("voltixclient", "mantello.png");

	@Unique
	private static boolean voltix$mantelloVoltix(AbstractClientPlayerEntity g) {
		VoltixClient v = VoltixClient.get();
		return v != null && v.utenti.mostraMantello(g.getUuid());
	}

	@Redirect(method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFFFFFF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/AbstractClientPlayerEntity;canRenderCapeTexture()Z"))
	private boolean voltix$puo(AbstractClientPlayerEntity g) {
		return g.canRenderCapeTexture() || voltix$mantelloVoltix(g);
	}

	@Redirect(method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFFFFFF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/AbstractClientPlayerEntity;getSkinId()Lnet/minecraft/util/Identifier;"))
	private Identifier voltix$texture(AbstractClientPlayerEntity g) {
		Identifier vero = g.canRenderCapeTexture() ? g.getSkinId() : null;
		if (vero != null) {
			return vero; // un mantello vero (es. Minecon) vince sempre
		}
		return voltix$mantelloVoltix(g) ? VOLTIX$MANTELLO : null;
	}

	@Unique
	private static float voltix$peso() {
		VoltixClient v = VoltixClient.get();
		MantelliPesantiModulo m = v == null ? null : v.moduli.get(MantelliPesantiModulo.class);
		return m != null && m.attivo() ? m.fattore() : 1f;
	}

	/** Rotazione "avanti/indietro": 6 gradi fissi + il movimento, che riduciamo. */
	@ModifyArg(method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFFFFFF)V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;rotate(FFFF)V", ordinal = 0), index = 0)
	private float voltix$avanti(float angolo) {
		return 6f + (angolo - 6f) * voltix$peso();
	}

	@ModifyArg(method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFFFFFF)V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;rotate(FFFF)V", ordinal = 1), index = 0)
	private float voltix$lato1(float angolo) {
		return angolo * voltix$peso();
	}

	@ModifyArg(method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFFFFFF)V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;rotate(FFFF)V", ordinal = 2), index = 0)
	private float voltix$lato2(float angolo) {
		return angolo * voltix$peso();
	}
}
