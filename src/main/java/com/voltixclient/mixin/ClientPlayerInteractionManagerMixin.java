package com.voltixclient.mixin;

import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.hud.ComboModulo;
import com.voltixclient.moduli.visuali.ParticelleModulo;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Quando colpisci qualcosa: lo diciamo al Combo Counter e al Particle Changer.
 * Solo per contare e mostrare effetti: non cambiamo niente del colpo.
 */
@Mixin(ClientPlayerInteractionManager.class)
public class ClientPlayerInteractionManagerMixin {
	@Inject(method = "attackEntity", at = @At("HEAD"))
	private void voltix$colpo(PlayerEntity giocatore, Entity colpito, CallbackInfo ci) {
		VoltixClient v = VoltixClient.get();
		if (v == null) {
			return;
		}
		ComboModulo.attacco(colpito);
		ParticelleModulo p = v.moduli.get(ParticelleModulo.class);
		if (p.attivo()) {
			p.attacco(colpito);
		}
	}
}
