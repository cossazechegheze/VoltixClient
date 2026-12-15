package com.voltixclient.mixin;

import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.visuali.Skin3DModulo;
import com.voltixclient.render.StratoSkin3D;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 3D Skins: aggiungiamo al disegno dei giocatori il nostro "strato 3D" e,
 * quando lo usiamo, nascondiamo lo strato piatto normale.
 * In prima persona (il braccio che vedi tu) lasciamo tutto com'è.
 */
@Mixin(PlayerEntityRenderer.class)
public class PlayerEntityRendererMixin {
	@Unique
	private boolean voltix$braccio = false;

	@Inject(method = "<init>(Lnet/minecraft/client/render/entity/EntityRenderDispatcher;Z)V", at = @At("TAIL"))
	private void voltix$aggiungiStrato(EntityRenderDispatcher dispatcher, boolean slim, CallbackInfo ci) {
		PlayerEntityRenderer questo = (PlayerEntityRenderer) (Object) this;
		((LivingEntityRendererAccessor) questo).voltix$aggiungi(new StratoSkin3D(questo));
	}

	@Inject(method = "setModelPose", at = @At("TAIL"))
	private void voltix$posa(AbstractClientPlayerEntity giocatore, CallbackInfo ci) {
		VoltixClient v = VoltixClient.get();
		if (v != null && !voltix$braccio && v.moduli.get(Skin3DModulo.class).usaPer(giocatore)) {
			Skin3DModulo.nascondiStratoPiatto(((PlayerEntityRenderer) (Object) this).getModel());
		}
	}

	@Inject(method = {"renderRightArm", "renderLeftArm"}, at = @At("HEAD"))
	private void voltix$braccioInizio(AbstractClientPlayerEntity giocatore, CallbackInfo ci) {
		voltix$braccio = true;
	}

	@Inject(method = {"renderRightArm", "renderLeftArm"}, at = @At("RETURN"))
	private void voltix$braccioFine(AbstractClientPlayerEntity giocatore, CallbackInfo ci) {
		voltix$braccio = false;
	}
}
