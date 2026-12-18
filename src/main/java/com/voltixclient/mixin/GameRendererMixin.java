package com.voltixclient.mixin;

import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.utilita.WaypointsModulo;
import com.voltixclient.moduli.visuali.FreelookModulo;
import com.voltixclient.moduli.visuali.MotionBlurModulo;
import com.voltixclient.moduli.visuali.ZoomModulo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * GameRenderer disegna ogni frame. Qui aggiungiamo:
 *  - lo zoom (cambia il campo visivo);
 *  - il freelook (la telecamera usa i NOSTRI angoli e il mouse muove loro);
 *  - il motion blur (prima dell'HUD, così le scritte restano nitide);
 *  - i waypoints (disegnati nel mondo, prima della mano).
 */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
	// ---------------- Hurt Cam ----------------

	/**
	 * In bobViewWhenHurt Minecraft fa 3 rotazioni per il colpo (più una se sei morto):
	 * la terza ("ordinal = 2" contando anche quella della morte) è l'inclinazione di lato.
	 * Moltiplichiamo solo quell'angolo per l'intensità scelta (0% = niente, 100% = normale).
	 */
	@org.spongepowered.asm.mixin.injection.ModifyArg(method = "bobViewWhenHurt(F)V",
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;rotate(FFFF)V", ordinal = 2), index = 0)
	private float voltix$hurtCam(float angolo) {
		VoltixClient v = VoltixClient.get();
		float nuovo = v == null ? angolo : angolo * v.moduli.get(com.voltixclient.moduli.visuali.HurtCamModulo.class).fattore();
		com.voltixclient.sviluppo.Osservatore.inclinazione(nuovo);
		return nuovo;
	}

	@Inject(method = "getFov(FZ)F", at = @At("RETURN"), cancellable = true)
	private void voltix$zoom(float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
		// changingFov è vero per il mondo e falso per la mano: zoomiamo solo il mondo.
		if (changingFov && VoltixClient.get() != null) {
			cir.setReturnValue(VoltixClient.get().moduli.get(ZoomModulo.class).modificaFov(cir.getReturnValue()));
		}
	}

	// ---------------- Freelook ----------------

	private static FreelookModulo voltix$freelook() {
		VoltixClient v = VoltixClient.get();
		FreelookModulo f = v == null ? null : v.moduli.get(FreelookModulo.class);
		return f != null && f.usando() ? f : null;
	}

	/** Il mouse: durante il freelook muove la telecamera e non il giocatore. */
	@Redirect(method = "render(FJ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/ClientPlayerEntity;increaseTransforms(FF)V"))
	private void voltix$mouse(ClientPlayerEntity giocatore, float dx, float dy) {
		FreelookModulo f = voltix$freelook();
		if (f != null) {
			f.muoviMouse(dx, dy);
		} else {
			giocatore.increaseTransforms(dx, dy);
		}
	}

	private static boolean voltix$camera(Entity e) {
		return e == MinecraftClient.getInstance().player && voltix$freelook() != null;
	}

	@Redirect(method = "transformCamera(F)V", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;yaw:F", opcode = 180))
	private float voltix$yaw(Entity e) {
		return voltix$camera(e) ? voltix$freelook().yaw() : e.yaw;
	}

	@Redirect(method = "transformCamera(F)V", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;prevYaw:F", opcode = 180))
	private float voltix$prevYaw(Entity e) {
		return voltix$camera(e) ? voltix$freelook().yaw() : e.prevYaw;
	}

	@Redirect(method = "transformCamera(F)V", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;pitch:F", opcode = 180))
	private float voltix$pitch(Entity e) {
		return voltix$camera(e) ? voltix$freelook().pitch() : e.pitch;
	}

	@Redirect(method = "transformCamera(F)V", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;prevPitch:F", opcode = 180))
	private float voltix$prevPitch(Entity e) {
		return voltix$camera(e) ? voltix$freelook().pitch() : e.prevPitch;
	}

	// ---------------- Motion blur ----------------

	@Inject(method = "render(FJ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/InGameHud;render(F)V"))
	private void voltix$motionBlur(float tickDelta, long nanoTime, CallbackInfo ci) {
		VoltixClient v = VoltixClient.get();
		if (v != null) {
			MotionBlurModulo m = v.moduli.get(MotionBlurModulo.class);
			if (m.attivo()) {
				m.applica();
			}
		}
	}

	// ---------------- Waypoints ----------------

	@Inject(method = "renderWorld(IFJ)V", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=hand"))
	private void voltix$waypoints(int filtro, float tickDelta, long limite, CallbackInfo ci) {
		VoltixClient v = VoltixClient.get();
		if (v != null) {
			WaypointsModulo w = v.moduli.get(WaypointsModulo.class);
			if (w.attivo()) {
				w.disegnaNelMondo(tickDelta);
			}
		}
	}
}
