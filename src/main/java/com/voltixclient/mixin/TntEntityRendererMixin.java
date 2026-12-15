package com.voltixclient.mixin;

import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.visuali.TntCountdownModulo;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.TntEntityRenderer;
import net.minecraft.entity.TntEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** TNT Countdown: sopra la TNT accesa scriviamo quanti secondi mancano all'esplosione. */
@Mixin(TntEntityRenderer.class)
public abstract class TntEntityRendererMixin extends EntityRenderer<TntEntity> {
	protected TntEntityRendererMixin(EntityRenderDispatcher dispatcher) {
		super(dispatcher);
	}

	@Inject(method = "render(Lnet/minecraft/entity/TntEntity;DDDFF)V", at = @At("TAIL"))
	private void voltix$conto(TntEntity tnt, double x, double y, double z, float yaw, float tickDelta, CallbackInfo ci) {
		VoltixClient v = VoltixClient.get();
		TntCountdownModulo m = v == null ? null : v.moduli.get(TntCountdownModulo.class);
		if (m != null && m.attivo()) {
			this.renderLabelIfPresent(tnt, m.testo(tnt.fuseTimer, tickDelta), x, y, z, 64);
		}
	}
}
