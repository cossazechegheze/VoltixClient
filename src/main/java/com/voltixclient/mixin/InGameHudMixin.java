package com.voltixclient.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.visuali.MirinoModulo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.util.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Disegna l'HUD di VoltixClient e il mirino personalizzato. */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
	/** "Shadow" = usiamo un metodo che esiste già dentro InGameHud. */
	@Shadow
	protected abstract boolean showCrosshair();

	/** Alla fine del disegno dell'HUD del gioco, disegniamo i nostri elementi. */
	@Inject(method = "render(F)V", at = @At("TAIL"))
	private void voltix$disegnaHud(float tickDelta, CallbackInfo ci) {
		if (VoltixClient.get() != null) {
			VoltixClient.get().disegnaHud();
			if (com.voltixclient.sviluppo.ProvaAutomatica.mostraTab) {
				// Solo nella prova automatica: mostriamo la lista Tab per lo screenshot.
				MinecraftClient mc = MinecraftClient.getInstance();
				Window w = new Window(mc);
				mc.inGameHud.getPlayerListWidget().tick(true);
				mc.inGameHud.getPlayerListWidget().render(w.getWidth(), mc.world.getScoreboard(), null);
			}
			GlStateManager.color(1, 1, 1, 1);
		}
	}

	/**
	 * Quando il gioco sta per disegnare il mirino: se il Mirino personalizzato
	 * è acceso disegniamo il nostro e diciamo al gioco di non disegnare il suo.
	 */
	@Redirect(method = "render(F)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/InGameHud;showCrosshair()Z"))
	private boolean voltix$mirino(InGameHud hud) {
		boolean mostra = showCrosshair();
		VoltixClient v = VoltixClient.get();
		if (!mostra || v == null) {
			return mostra;
		}
		MirinoModulo mirino = v.moduli.get(MirinoModulo.class);
		if (!mirino.attivo()) {
			return true;
		}
		Window finestra = new Window(MinecraftClient.getInstance());
		// (se in terza persona il mirino è nascosto, non disegna niente e nascondiamo anche quello del gioco)
		mirino.disegna(v.render, finestra.getScaledWidth() / 2.0, finestra.getScaledHeight() / 2.0, finestra.getScaleFactor());
		// Rimettiamo la texture delle icone, che il gioco usa subito dopo.
		MinecraftClient.getInstance().getTextureManager().bindTexture(net.minecraft.client.gui.DrawableHelper.GUI_ICONS_TEXTURE);
		return false;
	}
}
