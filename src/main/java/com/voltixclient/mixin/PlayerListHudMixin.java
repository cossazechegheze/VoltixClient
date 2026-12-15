package com.voltixclient.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.utilita.TabModulo;
import com.voltixclient.moduli.visuali.NametagModulo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * La lista dei giocatori (tasto Tab):
 *  - logo Voltix accanto ai giocatori che usano VoltixClient;
 *  - Tab Editor: ping in numeri, sfondo più o meno scuro, nascondi intestazione.
 *
 * Trucco per il logo: davanti al nome mettiamo un "segnaposto" invisibile
 * (§r§r) e due spazi. Il gioco così lascia lo spazio giusto, e quando sta per
 * scrivere un nome che inizia col segnaposto noi disegniamo il logo in quello spazio.
 */
@Mixin(PlayerListHud.class)
public class PlayerListHudMixin {
	@Unique
	private static final String SEGNAPOSTO = "§r§r  ";
	@Unique
	private static final Identifier VOLTIX$LOGO = new Identifier("voltixclient", "icon.png");

	@Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/PlayerListHud;getPlayerName(Lnet/minecraft/client/network/PlayerListEntry;)Ljava/lang/String;"))
	private String voltix$nome(PlayerListHud hud, PlayerListEntry voce) {
		String nome = hud.getPlayerName(voce);
		VoltixClient v = VoltixClient.get();
		if (v != null && v.moduli.get(NametagModulo.class).logoTab() && voce.getProfile().getId() != null
				&& v.utenti.mostraLogo(voce.getProfile().getId())) {
			return SEGNAPOSTO + nome;
		}
		return nome;
	}

	@Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/font/TextRenderer;drawWithShadow(Ljava/lang/String;FFI)I"))
	private int voltix$scrivi(TextRenderer font, String testo, float x, float y, int colore) {
		int dove = testo.indexOf(SEGNAPOSTO);
		if (dove >= 0 && dove <= 2) {
			MinecraftClient.getInstance().getTextureManager().bindTexture(VOLTIX$LOGO);
			GlStateManager.enableBlend();
			GlStateManager.color(1f, 1f, 1f, 1f);
			DrawableHelper.drawTexture((int) x, (int) y, 0, 0, 8, 8, 8, 8);
		}
		return font.drawWithShadow(testo, x, y, colore);
	}

	@Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/PlayerListHud;fill(IIIII)V"))
	private void voltix$sfondo(int x1, int y1, int x2, int y2, int colore) {
		VoltixClient v = VoltixClient.get();
		DrawableHelper.fill(x1, y1, x2, y2, v == null ? colore : v.moduli.get(TabModulo.class).coloreSfondo(colore));
	}

	@Redirect(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/hud/PlayerListHud;header:Lnet/minecraft/text/Text;", opcode = 180))
	private Text voltix$intestazione(PlayerListHud hud) {
		return voltix$nascondi() ? null : ((PlayerListHudAccessor) hud).voltix$header();
	}

	@Redirect(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/hud/PlayerListHud;footer:Lnet/minecraft/text/Text;", opcode = 180))
	private Text voltix$piede(PlayerListHud hud) {
		return voltix$nascondi() ? null : ((PlayerListHudAccessor) hud).voltix$footer();
	}

	@Unique
	private static boolean voltix$nascondi() {
		VoltixClient v = VoltixClient.get();
		return v != null && v.moduli.get(TabModulo.class).nascondiTesti();
	}

	/** Ping in numeri al posto delle tacche. */
	@Inject(method = "renderLatencyIcon", at = @At("HEAD"), cancellable = true)
	private void voltix$ping(int larghezza, int x, int y, PlayerListEntry voce, CallbackInfo ci) {
		VoltixClient v = VoltixClient.get();
		if (v == null || !v.moduli.get(TabModulo.class).pingNumero()) {
			return;
		}
		TextRenderer font = MinecraftClient.getInstance().textRenderer;
		int ms = voce.getLatency();
		String testo = ms < 0 ? "?" : String.valueOf(ms);
		GlStateManager.pushMatrix();
		float scala = 0.75f; // un po' più piccolo, così sta nello spazio delle tacche
		GlStateManager.translate(x + larghezza - 1 - font.getStringWidth(testo) * scala, y + 1, 0);
		GlStateManager.scale(scala, scala, 1);
		font.drawWithShadow(testo, 0, 0, TabModulo.colorePing(ms));
		GlStateManager.popMatrix();
		ci.cancel();
	}
}
