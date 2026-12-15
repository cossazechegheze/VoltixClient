package com.voltixclient.mixin;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.moduli.visuali.ColoreColpoModulo;
import com.voltixclient.moduli.visuali.FreelookModulo;
import com.voltixclient.moduli.visuali.NametagModulo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.FloatBuffer;

/**
 * Disegno delle creature e dei giocatori:
 *  - Nametags: nascondi i nomi degli altri / mostra il tuo in terza persona (F5) e col freelook;
 *  - Hit Color: il colore del "lampo" quando qualcuno viene colpito (di base rosso).
 */
@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {
	@Inject(method = "hasLabel(Lnet/minecraft/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
	private void voltix$nome(LivingEntity entita, CallbackInfoReturnable<Boolean> cir) {
		VoltixClient v = VoltixClient.get();
		if (v == null) {
			return;
		}
		NametagModulo n = v.moduli.get(NametagModulo.class);
		if (!n.attivo() || !(entita instanceof PlayerEntity)) {
			return;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (entita == mc.player) {
			boolean daFuori = mc.options.perspective > 0 || v.moduli.get(FreelookModulo.class).usando();
			if (n.mioInTerzaPersona() && daFuori && MinecraftClient.isHudEnabled() && !entita.isInvisible()) {
				cir.setReturnValue(true);
			}
		} else if (!n.mostraAltri()) {
			cir.setReturnValue(false);
		}
	}

	// Il gioco mette nel "buffer" i numeri 1, 0, 0, 0.3 (rosso, verde, blu, trasparenza).
	// Noi li sostituiamo con il colore scelto, uno alla volta.
	private static float voltix$parte(float originale, int quale) {
		VoltixClient v = VoltixClient.get();
		ColoreColpoModulo m = v == null ? null : v.moduli.get(ColoreColpoModulo.class);
		if (m == null || !m.attivo()) {
			return originale;
		}
		int c = m.colore();
		switch (quale) {
			case 0: return Colori.rosso(c) / 255f;
			case 1: return Colori.verde(c) / 255f;
			case 2: return Colori.blu(c) / 255f;
			default: return Colori.alfa(c) / 255f;
		}
	}

	@Redirect(method = "method_10252", at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 0, remap = false))
	private FloatBuffer voltix$rosso(FloatBuffer b, float f) {
		return b.put(voltix$parte(f, 0));
	}

	@Redirect(method = "method_10252", at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 1, remap = false))
	private FloatBuffer voltix$verde(FloatBuffer b, float f) {
		return b.put(voltix$parte(f, 1));
	}

	@Redirect(method = "method_10252", at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 2, remap = false))
	private FloatBuffer voltix$blu(FloatBuffer b, float f) {
		return b.put(voltix$parte(f, 2));
	}

	@Redirect(method = "method_10252", at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 3, remap = false))
	private FloatBuffer voltix$alfa(FloatBuffer b, float f) {
		return b.put(voltix$parte(f, 3));
	}
}
