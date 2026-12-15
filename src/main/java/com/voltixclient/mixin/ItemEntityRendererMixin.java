package com.voltixclient.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.visuali.FisicaOggettiModulo;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformation;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Item Physics: gli oggetti per terra stanno sdraiati invece di girare e
 * galleggiare; mentre cadono ruotano su se stessi.
 * Questo metodo del gioco decide posizione e rotazione dell'oggetto: lo sostituiamo.
 */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin {
	@Shadow
	protected abstract int method_10222(ItemStack stack);

	@Inject(method = "method_10221", at = @At("HEAD"), cancellable = true)
	private void voltix$fisica(ItemEntity oggetto, double x, double y, double z, float tickDelta, BakedModel modello, CallbackInfoReturnable<Integer> cir) {
		VoltixClient v = VoltixClient.get();
		FisicaOggettiModulo m = v == null ? null : v.moduli.get(FisicaOggettiModulo.class);
		if (m == null || !m.attivo()) {
			return;
		}
		ItemStack stack = oggetto.getItemStack();
		if (stack == null || stack.getItem() == null) {
			cir.setReturnValue(0);
			return;
		}
		boolean blocco = modello.hasDepth();
		int quanti = method_10222(stack);
		float scalaY = modello.getTransformation().getTransformation(ModelTransformation.Mode.GROUND).scale.y;
		// Ogni oggetto ha una sua direzione "a caso" (ma sempre la stessa).
		float direzione = (oggetto.getEntityId() * 47) % 360;
		if (blocco) {
			GlStateManager.translate((float) x, (float) y + 0.25f * scalaY, (float) z);
			GlStateManager.rotate(direzione, 0f, 1f, 0f);
		} else {
			GlStateManager.translate((float) x, (float) y + 0.02f, (float) z);
			GlStateManager.rotate(direzione, 0f, 1f, 0f);
			GlStateManager.rotate(90f, 1f, 0f, 0f); // sdraiato
			if (!oggetto.onGround) {
				float giro = (oggetto.getAge() + tickDelta) * (float) m.velocita() * 8f;
				GlStateManager.rotate(giro, 1f, 0f, 0f);
			}
			// le copie dello stesso oggetto si impilano una sopra l'altra
			float n = -0.046875f * (quanti - 1) * 0.5f;
			GlStateManager.translate(0f, 0f, n);
		}
		GlStateManager.color(1f, 1f, 1f, 1f);
		cir.setReturnValue(quanti);
	}
}
