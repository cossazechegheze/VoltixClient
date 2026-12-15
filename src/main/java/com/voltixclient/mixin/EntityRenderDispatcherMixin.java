package com.voltixclient.mixin;

import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.visuali.FreelookModulo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Il "dispatcher" sa da che parte guarda la telecamera: serve per girare
 * nomi ed etichette verso di noi. Col freelook gli diamo gli angoli della telecamera.
 */
@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin {
	private static FreelookModulo voltix$f(Entity e) {
		VoltixClient v = VoltixClient.get();
		if (v == null || e != MinecraftClient.getInstance().player) {
			return null;
		}
		FreelookModulo f = v.moduli.get(FreelookModulo.class);
		return f.usando() ? f : null;
	}

	private static final String METODO = "updateCamera(Lnet/minecraft/world/World;Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/entity/Entity;Lnet/minecraft/entity/Entity;Lnet/minecraft/client/option/GameOptions;F)V";

	@Redirect(method = METODO, at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;yaw:F", opcode = 180))
	private float voltix$yaw(Entity e) {
		FreelookModulo f = voltix$f(e);
		return f != null ? f.yaw() : e.yaw;
	}

	@Redirect(method = METODO, at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;prevYaw:F", opcode = 180))
	private float voltix$prevYaw(Entity e) {
		FreelookModulo f = voltix$f(e);
		return f != null ? f.yaw() : e.prevYaw;
	}

	@Redirect(method = METODO, at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;pitch:F", opcode = 180))
	private float voltix$pitch(Entity e) {
		FreelookModulo f = voltix$f(e);
		return f != null ? f.pitch() : e.pitch;
	}

	@Redirect(method = METODO, at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;prevPitch:F", opcode = 180))
	private float voltix$prevPitch(Entity e) {
		FreelookModulo f = voltix$f(e);
		return f != null ? f.pitch() : e.prevPitch;
	}
}
