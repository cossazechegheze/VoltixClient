package com.voltixclient.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.visuali.NametagModulo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ChatUtil;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Il logo Voltix a sinistra del nome, sopra la testa dei giocatori che usano
 * VoltixClient (lo sa il server Voltix). Lo vedono solo gli utenti VoltixClient,
 * perché solo la nostra mod lo disegna.
 *
 * Il gioco scrive il nome due volte: una "fantasma" (visibile anche dietro i muri)
 * e una piena. Noi disegniamo il logo nello stesso modo, subito prima del testo.
 */
@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
	@Unique
	private static final Identifier VOLTIX$LOGO = new Identifier("voltixclient", "icon.png");
	@Unique
	private boolean voltix$logo = false;

	private static final String METODO = "renderLabelIfPresent(Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)V";

	@Inject(method = METODO, at = @At("HEAD"))
	private void voltix$controlla(Entity entita, String testo, double x, double y, double z, int distanza, CallbackInfo ci) {
		voltix$logo = false;
		VoltixClient v = VoltixClient.get();
		if (v == null || !(entita instanceof PlayerEntity)) {
			return;
		}
		NametagModulo n = v.moduli.get(NametagModulo.class);
		if (!n.logo()) {
			return;
		}
		PlayerEntity p = (PlayerEntity) entita;
		// Solo l'etichetta del nome (non quella del punteggio sotto al nome).
		String pulito = ChatUtil.stripTextFormat(testo);
		if (pulito != null && pulito.contains(p.getGameProfile().getName()) && v.utenti.mostraLogo(p.getUuid())) {
			voltix$logo = true;
		}
	}

	/** Allarghiamo lo sfondo nero dell'etichetta per far posto al logo. */
	@Redirect(method = METODO, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/font/TextRenderer;getStringWidth(Ljava/lang/String;)I", ordinal = 0))
	private int voltix$larghezza(TextRenderer font, String testo) {
		return font.getStringWidth(testo) + (voltix$logo ? 22 : 0);
	}

	@Redirect(method = METODO, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/font/TextRenderer;draw(Ljava/lang/String;III)I", ordinal = 0))
	private int voltix$testoFantasma(TextRenderer font, String testo, int x, int y, int colore) {
		if (voltix$logo) {
			voltix$disegnaLogo(x, y, 0.13f);
		}
		return font.draw(testo, x, y, colore);
	}

	@Redirect(method = METODO, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/font/TextRenderer;draw(Ljava/lang/String;III)I", ordinal = 1))
	private int voltix$testoPieno(TextRenderer font, String testo, int x, int y, int colore) {
		if (voltix$logo) {
			voltix$disegnaLogo(x, y, 1f);
		}
		return font.draw(testo, x, y, colore);
	}

	@Unique
	private static void voltix$disegnaLogo(int xTesto, int y, float alfa) {
		MinecraftClient.getInstance().getTextureManager().bindTexture(VOLTIX$LOGO);
		GlStateManager.enableTexture();
		GlStateManager.enableBlend();
		GlStateManager.color(1f, 1f, 1f, alfa);
		float x0 = xTesto - 11;
		float y0 = y - 1;
		Tessellator t = Tessellator.getInstance();
		BufferBuilder bb = t.getBuffer();
		bb.begin(7, VertexFormats.POSITION_TEXTURE);
		bb.vertex(x0, y0, 0).texture(0, 0).next();
		bb.vertex(x0, y0 + 9, 0).texture(0, 1).next();
		bb.vertex(x0 + 9, y0 + 9, 0).texture(1, 1).next();
		bb.vertex(x0 + 9, y0, 0).texture(1, 0).next();
		t.draw();
		GlStateManager.color(1f, 1f, 1f, 1f);
	}
}
