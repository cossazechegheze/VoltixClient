package com.voltixclient.mixin;

import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.visuali.ColoreIncantesimoModulo;
import com.voltixclient.moduli.visuali.PozioniLucentiModulo;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PotionItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Il "luccichio" degli oggetti incantati (glint):
 *  - Glint Color: lo coloriamo come vuoi tu (di base è viola);
 *  - Shiny Pots: le pozioni luccicano del loro colore.
 */
@Mixin(ItemRenderer.class)
public class ItemRendererMixin {
	/** L'oggetto che si sta disegnando adesso (serve per sapere se è una pozione). */
	@Unique
	private static ItemStack voltix$oggetto = null;

	@Inject(method = "renderItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/BakedModel;)V", at = @At("HEAD"))
	private void voltix$ricorda(ItemStack stack, BakedModel modello, CallbackInfo ci) {
		voltix$oggetto = stack;
	}

	@ModifyConstant(method = "renderGlint(Lnet/minecraft/client/render/model/BakedModel;)V", constant = @Constant(intValue = -8372020))
	private int voltix$colore(int originale) {
		VoltixClient v = VoltixClient.get();
		if (v == null) {
			return originale;
		}
		ItemStack s = voltix$oggetto;
		PozioniLucentiModulo pozioni = v.moduli.get(PozioniLucentiModulo.class);
		if (s != null && s.getItem() instanceof PotionItem && pozioni.usaColorePozione()) {
			return 0xFF000000 | s.getItem().getDisplayColor(s, 0);
		}
		ColoreIncantesimoModulo glint = v.moduli.get(ColoreIncantesimoModulo.class);
		return glint.attivo() ? glint.colore() : originale;
	}
}
