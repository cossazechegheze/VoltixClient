package com.voltixclient.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.visuali.NametagModulo;
import com.voltixclient.render.EtichettaNome;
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
 * Sul nametag (il nome sopra la testa) dei giocatori che usano VoltixClient:
 *   [corona] [logo Voltix] Nome
 *  - il logo Voltix: per chi usa VoltixClient e l'ha scelto (lo sa il server Voltix);
 *  - la corona: SOLO per i developer veri che la mostrano (lo decide SOLO il server Voltix).
 * Li vedono solo gli utenti VoltixClient, perché solo la nostra mod li disegna.
 * La corona c'è SOLO qui: non nella lista Tab, non in chat.
 *
 * Il gioco scrive il nome due volte: una "fantasma" (visibile anche dietro i muri)
 * e una piena. Noi disegniamo corona e logo nello stesso modo, subito prima del testo.
 */
@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
	@Unique
	private static final Identifier VOLTIX$LOGO = new Identifier("voltixclient", "icon.png");
	@Unique
	private static final Identifier VOLTIX$CORONA = new Identifier("voltixclient", "textures/corona.png");
	@Unique
	private boolean voltix$logo = false;
	@Unique
	private boolean voltix$corona = false;

	private static final String METODO = "renderLabelIfPresent(Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)V";

	@Inject(method = METODO, at = @At("HEAD"))
	private void voltix$controlla(Entity entita, String testo, double x, double y, double z, int distanza, CallbackInfo ci) {
		voltix$logo = false;
		voltix$corona = false;
		VoltixClient v = VoltixClient.get();
		if (v == null || !(entita instanceof PlayerEntity)) {
			return;
		}
		PlayerEntity p = (PlayerEntity) entita;
		// Solo l'etichetta del nome (non quella del punteggio sotto al nome).
		String pulito = ChatUtil.stripTextFormat(testo);
		if (pulito == null || !pulito.contains(p.getGameProfile().getName())) {
			return;
		}
		NametagModulo n = v.moduli.get(NametagModulo.class);
		voltix$logo = n.logo() && v.utenti.mostraLogo(p.getUuid());
		voltix$corona = v.utenti.mostraCorona(p.getUuid());
	}

	/** Allarghiamo lo sfondo nero dell'etichetta per far posto a corona e logo. */
	@Redirect(method = METODO, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/font/TextRenderer;getStringWidth(Ljava/lang/String;)I", ordinal = 0))
	private int voltix$larghezza(TextRenderer font, String testo) {
		return font.getStringWidth(testo) + EtichettaNome.larghezzaInPiu(voltix$corona, voltix$logo);
	}

	@Redirect(method = METODO, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/font/TextRenderer;draw(Ljava/lang/String;III)I", ordinal = 0))
	private int voltix$testoFantasma(TextRenderer font, String testo, int x, int y, int colore) {
		voltix$disegnaIcone(x, y, 0.13f);
		return font.draw(testo, x, y, colore);
	}

	@Redirect(method = METODO, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/font/TextRenderer;draw(Ljava/lang/String;III)I", ordinal = 1))
	private int voltix$testoPieno(TextRenderer font, String testo, int x, int y, int colore) {
		voltix$disegnaIcone(x, y, 1f);
		return font.draw(testo, x, y, colore);
	}

	@Unique
	private void voltix$disegnaIcone(int xTesto, int y, float alfa) {
		if (voltix$logo) {
			voltix$disegna(VOLTIX$LOGO, xTesto + EtichettaNome.xLogo(), y + EtichettaNome.Y_LOGO, EtichettaNome.LATO_LOGO, EtichettaNome.LATO_LOGO, alfa);
		}
		if (voltix$corona) {
			voltix$disegna(VOLTIX$CORONA, xTesto + EtichettaNome.xCorona(voltix$logo), y + EtichettaNome.Y_CORONA,
				EtichettaNome.LARGHEZZA_CORONA, EtichettaNome.ALTEZZA_CORONA, alfa);
		}
	}

	@Unique
	private static void voltix$disegna(Identifier immagine, float x0, float y0, float l, float a, float alfa) {
		MinecraftClient.getInstance().getTextureManager().bindTexture(immagine);
		GlStateManager.enableTexture();
		GlStateManager.enableBlend();
		GlStateManager.color(1f, 1f, 1f, alfa);
		Tessellator t = Tessellator.getInstance();
		BufferBuilder bb = t.getBuffer();
		bb.begin(7, VertexFormats.POSITION_TEXTURE);
		bb.vertex(x0, y0, 0).texture(0, 0).next();
		bb.vertex(x0, y0 + a, 0).texture(0, 1).next();
		bb.vertex(x0 + l, y0 + a, 0).texture(1, 1).next();
		bb.vertex(x0 + l, y0, 0).texture(1, 0).next();
		t.draw();
		GlStateManager.color(1f, 1f, 1f, 1f);
	}
}
