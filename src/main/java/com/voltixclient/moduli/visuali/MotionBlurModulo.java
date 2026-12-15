package com.voltixclient.moduli.visuali;

import com.mojang.blaze3d.platform.GLX;
import com.mojang.blaze3d.platform.GlStateManager;
import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import org.lwjgl.opengl.GL11;

/**
 * Motion Blur: i movimenti lasciano una leggera "scia", come nei film.
 *
 * Come funziona (è semplice!):
 *  - teniamo una copia dell'immagine del frame precedente (in una "texture");
 *  - a ogni nuovo frame disegniamo quella copia SOPRA il mondo, mezza trasparente;
 *  - poi copiamo il risultato, che diventa la "copia" del prossimo frame.
 * Lo facciamo PRIMA di disegnare l'HUD, così scritte e barra degli oggetti restano nitide.
 *
 * Spento di base: costa un po' di prestazioni.
 */
public class MotionBlurModulo extends Modulo {
	private final ImpNumero intensita = aggiungi(new ImpNumero("intensita_blur", 50, 10, 90, 5));

	private Framebuffer copia = null;
	private boolean primoFrame = true;

	public MotionBlurModulo() {
		super("motion_blur", Categoria.VISUALI, false);
	}

	/** Chiamato dal mixin dopo il mondo e prima dell'HUD. */
	public void applica() {
		MinecraftClient mc = MinecraftClient.getInstance();
		Framebuffer schermo = mc.getFramebuffer();
		if (!GLX.supportsFbo() || schermo == null || mc.world == null) {
			return;
		}
		int l = schermo.textureWidth;
		int a = schermo.textureHeight;
		if (copia == null || copia.textureWidth != l || copia.textureHeight != a) {
			if (copia != null) {
				copia.delete();
			}
			copia = new Framebuffer(l, a, false);
			copia.setTexFilter(GL11.GL_LINEAR);
			primoFrame = true;
		}
		schermo.bind(true);
		if (!primoFrame) {
			disegnaCopia((float) (intensita.valore() / 100.0));
		}
		// Copiamo quello che c'è adesso sullo schermo nella texture "copia".
		GlStateManager.bindTexture(copia.colorAttachment);
		GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, l, a);
		GlStateManager.bindTexture(0);
		primoFrame = false;
	}

	/** Disegna la copia del frame precedente su tutto lo schermo, trasparente. */
	private void disegnaCopia(float alfa) {
		GlStateManager.matrixMode(GL11.GL_PROJECTION);
		GlStateManager.pushMatrix();
		GlStateManager.loadIdentity();
		GlStateManager.matrixMode(GL11.GL_MODELVIEW);
		GlStateManager.pushMatrix();
		GlStateManager.loadIdentity();
		GlStateManager.disableDepthTest();
		GlStateManager.depthMask(false);
		GlStateManager.disableAlphaTest();
		GlStateManager.disableLighting();
		GlStateManager.enableTexture();
		GlStateManager.enableBlend();
		GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GlStateManager.bindTexture(copia.colorAttachment);
		GlStateManager.color(1f, 1f, 1f, alfa);
		// Coordinate da -1 a 1 = tutto lo schermo (le matrici sono "identità").
		GL11.glBegin(GL11.GL_QUADS);
		GL11.glTexCoord2f(0, 0);
		GL11.glVertex2f(-1, -1);
		GL11.glTexCoord2f(1, 0);
		GL11.glVertex2f(1, -1);
		GL11.glTexCoord2f(1, 1);
		GL11.glVertex2f(1, 1);
		GL11.glTexCoord2f(0, 1);
		GL11.glVertex2f(-1, 1);
		GL11.glEnd();
		GlStateManager.color(1f, 1f, 1f, 1f);
		GlStateManager.depthMask(true);
		GlStateManager.enableDepthTest();
		GlStateManager.enableAlphaTest();
		GlStateManager.matrixMode(GL11.GL_PROJECTION);
		GlStateManager.popMatrix();
		GlStateManager.matrixMode(GL11.GL_MODELVIEW);
		GlStateManager.popMatrix();
	}

	@Override
	protected void allaDisattivazione() {
		primoFrame = true;
		if (copia != null) {
			copia.delete();
			copia = null;
		}
	}

	@Override
	public String icona() {
		return "sfocatura";
	}
}
