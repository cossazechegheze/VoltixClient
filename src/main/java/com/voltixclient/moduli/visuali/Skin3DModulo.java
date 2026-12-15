package com.voltixclient.moduli.visuali;

import com.mojang.blaze3d.platform.GlStateManager;
import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerModelPart;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.client.texture.Texture;
import net.minecraft.util.Identifier;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * 3D Skins: il "secondo strato" della skin (cappello, giacca, maniche, pantaloni)
 * diventa fatto di tanti cubetti in rilievo, invece di essere un foglio piatto.
 *
 * Come funziona:
 *  1. leggiamo i pixel della skin dalla scheda video (una volta sola per skin);
 *  2. per ogni pixel NON trasparente dello strato esterno creiamo un cubetto,
 *     colorato con quel pixel;
 *  3. mettiamo tutti i cubetti in una "display list" (un disegno già pronto
 *     dentro la scheda video), così disegnarli è velocissimo.
 * Lo facciamo solo per i giocatori vicini (per le prestazioni): da lontano
 * resta lo strato piatto normale, che tanto non si distingue.
 */
public class Skin3DModulo extends Modulo {
	private final ImpNumero distanza = aggiungi(new ImpNumero("distanza_3d", 12, 4, 32, 1));

	/** Le parti dello strato esterno, nell'ordine: cappello, giacca, maniche, pantaloni. */
	private static final int CAPPELLO = 0;
	private static final int GIACCA = 1;
	private static final int MANICA_DESTRA = 2;
	private static final int MANICA_SINISTRA = 3;
	private static final int GAMBA_DESTRA = 4;
	private static final int GAMBA_SINISTRA = 5;

	/** I disegni già pronti per ogni skin: chiave = id della texture + "slim". */
	private final Map<String, int[]> liste = new HashMap<>();

	public Skin3DModulo() {
		super("skin_3d", Categoria.VISUALI, false);
	}

	/** Vero se per questo giocatore usiamo lo strato 3D (modulo acceso e giocatore vicino). */
	public boolean usaPer(AbstractClientPlayerEntity giocatore) {
		if (!attivo()) {
			return false;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.getCameraEntity() == null) {
			return false;
		}
		double d = distanza.valore();
		return giocatore.squaredDistanceTo(mc.getCameraEntity()) <= d * d;
	}

	/** Nasconde le parti piatte dello strato esterno (le disegniamo noi in 3D). */
	public static void nascondiStratoPiatto(PlayerEntityModel modello) {
		modello.hat.visible = false;
		modello.jacket.visible = false;
		modello.leftSleeve.visible = false;
		modello.rightSleeve.visible = false;
		modello.leftPants.visible = false;
		modello.rightPants.visible = false;
	}

	/** Chiamato dalla "feature" aggiunta al disegno dei giocatori. */
	public void disegna(AbstractClientPlayerEntity giocatore, PlayerEntityModel modello, float scala) {
		Identifier skin = giocatore.getCapeId(); // (nei nomi Yarn 1.8.9 "getCapeId" restituisce la SKIN)
		if (skin == null) {
			return;
		}
		Texture texture = MinecraftClient.getInstance().getTextureManager().getTexture(skin);
		if (texture == null) {
			return;
		}
		boolean slim = "slim".equals(giocatore.getModel());
		String chiave = texture.getGlId() + (slim ? "s" : "c");
		int[] lista = liste.get(chiave);
		if (lista == null) {
			lista = costruisci(texture.getGlId(), slim);
			liste.put(chiave, lista);
		}
		if (lista[0] == 0) {
			return; // skin illeggibile
		}
		MinecraftClient.getInstance().getTextureManager().bindTexture(skin);
		GlStateManager.color(1f, 1f, 1f, 1f);
		GlStateManager.disableCull(); // i cubetti si vedono da tutti i lati
		disegnaParte(giocatore, modello.head, lista[CAPPELLO], scala, PlayerModelPart.HAT);
		disegnaParte(giocatore, modello.body, lista[GIACCA], scala, PlayerModelPart.JACKET);
		disegnaParte(giocatore, modello.rightArm, lista[MANICA_DESTRA], scala, PlayerModelPart.RIGHT_SLEEVE);
		disegnaParte(giocatore, modello.leftArm, lista[MANICA_SINISTRA], scala, PlayerModelPart.LEFT_SLEEVE);
		disegnaParte(giocatore, modello.rightLeg, lista[GAMBA_DESTRA], scala, PlayerModelPart.RIGHT_PANTS_LEG);
		disegnaParte(giocatore, modello.leftLeg, lista[GAMBA_SINISTRA], scala, PlayerModelPart.LEFT_PANTS_LEG);
	}

	private static void disegnaParte(AbstractClientPlayerEntity g, ModelPart base, int lista, float scala, PlayerModelPart parte) {
		if (lista == 0 || !base.visible || base.hide || !g.isPartVisible(parte)) {
			return;
		}
		GlStateManager.pushMatrix();
		if (g.isSneaking()) {
			GlStateManager.translate(0f, 0.2f, 0f); // come fa il modello quando ti abbassi
		}
		base.preRender(scala); // segue la posizione e la rotazione della parte (testa, braccio...)
		GlStateManager.scale(scala, scala, scala); // da qui in poi 1 unità = 1 pixel della skin
		GlStateManager.callList(lista);
		GlStateManager.popMatrix();
	}

	// ------------------------------------------------------------------
	// Costruzione dei cubetti
	// ------------------------------------------------------------------

	/** Legge i pixel della skin (64x64) e crea le 6 liste di cubetti. */
	private static int[] costruisci(int idTexture, boolean slim) {
		int[] liste = new int[6];
		GlStateManager.bindTexture(idTexture);
		int l = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
		int a = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
		if (l != 64 || a != 64) {
			return liste; // skin vecchio formato o in caricamento: niente 3D
		}
		ByteBuffer pixel = BufferUtils.createByteBuffer(64 * 64 * 4);
		GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixel);
		int braccio = slim ? 3 : 4;
		// (u, v) dello strato esterno, posizione e misure del cubo base, spessore dei cubetti
		liste[CAPPELLO] = lista(pixel, 32, 0, -4, -8, -4, 8, 8, 8, 1.0f);
		liste[GIACCA] = lista(pixel, 16, 32, -4, 0, -2, 8, 12, 4, 0.75f);
		liste[MANICA_DESTRA] = lista(pixel, 40, 32, slim ? -2 : -3, -2, -2, braccio, 12, 4, 0.75f);
		liste[MANICA_SINISTRA] = lista(pixel, 48, 48, -1, -2, -2, braccio, 12, 4, 0.75f);
		liste[GAMBA_DESTRA] = lista(pixel, 0, 32, -2, 0, -2, 4, 12, 4, 0.75f);
		liste[GAMBA_SINISTRA] = lista(pixel, 0, 48, -2, 0, -2, 4, 12, 4, 0.75f);
		return liste;
	}

	private static int alfa(ByteBuffer p, int x, int y) {
		return p.get((y * 64 + x) * 4 + 3) & 0xFF;
	}

	/**
	 * Crea la lista di cubetti per una parte. Le 6 facce della skin sono disposte
	 * come in ModelBox di Minecraft (sopra, sotto, lati, davanti, dietro).
	 */
	private static int lista(ByteBuffer p, int u, int v, float x0, float y0, float z0, int w, int h, int d, float spessore) {
		int id = GL11.glGenLists(1);
		GL11.glNewList(id, GL11.GL_COMPILE);
		GL11.glBegin(GL11.GL_QUADS);
		float x1 = x0 + w;
		float y1 = y0 + h;
		float z1 = z0 + d;
		float s = spessore;
		// davanti (z = z0): x cresce con u, y cresce con v
		for (int i = 0; i < w; i++) {
			for (int j = 0; j < h; j++) {
				cubetto(p, u + d + i, v + d + j, x0 + i, y0 + j, z0 - s, 1, 1, s);
			}
		}
		// dietro (z = z1): x diminuisce con u
		for (int i = 0; i < w; i++) {
			for (int j = 0; j < h; j++) {
				cubetto(p, u + 2 * d + w + i, v + d + j, x1 - 1 - i, y0 + j, z1, 1, 1, s);
			}
		}
		// lato x = x0: z diminuisce con u
		for (int i = 0; i < d; i++) {
			for (int j = 0; j < h; j++) {
				cubetto(p, u + i, v + d + j, x0 - s, y0 + j, z1 - 1 - i, s, 1, 1);
			}
		}
		// lato x = x1: z cresce con u
		for (int i = 0; i < d; i++) {
			for (int j = 0; j < h; j++) {
				cubetto(p, u + d + w + i, v + d + j, x1, y0 + j, z0 + i, s, 1, 1);
			}
		}
		// sopra (y = y0): x cresce con u, z diminuisce con v
		for (int i = 0; i < w; i++) {
			for (int j = 0; j < d; j++) {
				cubetto(p, u + d + i, v + j, x0 + i, y0 - s, z1 - 1 - j, 1, s, 1);
			}
		}
		// sotto (y = y1): x cresce con u, z diminuisce con v
		for (int i = 0; i < w; i++) {
			for (int j = 0; j < d; j++) {
				cubetto(p, u + d + w + i, v + j, x0 + i, y1, z1 - 1 - j, 1, s, 1);
			}
		}
		GL11.glEnd();
		GL11.glEndList();
		return id;
	}

	/** Un cubetto colorato con il pixel (px, py) della skin. Salta i pixel trasparenti. */
	private static void cubetto(ByteBuffer p, int px, int py, float x, float y, float z, float lx, float ly, float lz) {
		if (px < 0 || py < 0 || px >= 64 || py >= 64 || alfa(p, px, py) < 30) {
			return;
		}
		// Tutte le facce usano il centro dello stesso pixel: così il cubetto ha un colore solo.
		float tu = (px + 0.5f) / 64f;
		float tv = (py + 0.5f) / 64f;
		GL11.glTexCoord2f(tu, tv);
		float xa = x + lx;
		float ya = y + ly;
		float za = z + lz;
		// -Z
		GL11.glNormal3f(0, 0, -1);
		GL11.glVertex3f(x, y, z);
		GL11.glVertex3f(xa, y, z);
		GL11.glVertex3f(xa, ya, z);
		GL11.glVertex3f(x, ya, z);
		// +Z
		GL11.glNormal3f(0, 0, 1);
		GL11.glVertex3f(x, y, za);
		GL11.glVertex3f(x, ya, za);
		GL11.glVertex3f(xa, ya, za);
		GL11.glVertex3f(xa, y, za);
		// -X
		GL11.glNormal3f(-1, 0, 0);
		GL11.glVertex3f(x, y, z);
		GL11.glVertex3f(x, ya, z);
		GL11.glVertex3f(x, ya, za);
		GL11.glVertex3f(x, y, za);
		// +X
		GL11.glNormal3f(1, 0, 0);
		GL11.glVertex3f(xa, y, z);
		GL11.glVertex3f(xa, y, za);
		GL11.glVertex3f(xa, ya, za);
		GL11.glVertex3f(xa, ya, z);
		// -Y (sopra, perché nei modelli di Minecraft la y cresce verso il basso)
		GL11.glNormal3f(0, -1, 0);
		GL11.glVertex3f(x, y, z);
		GL11.glVertex3f(x, y, za);
		GL11.glVertex3f(xa, y, za);
		GL11.glVertex3f(xa, y, z);
		// +Y
		GL11.glNormal3f(0, 1, 0);
		GL11.glVertex3f(x, ya, z);
		GL11.glVertex3f(xa, ya, z);
		GL11.glVertex3f(xa, ya, za);
		GL11.glVertex3f(x, ya, za);
	}

	@Override
	protected void allaDisattivazione() {
		// Liberiamo la memoria della scheda video.
		for (int[] l : liste.values()) {
			for (int id : l) {
				if (id != 0) {
					GL11.glDeleteLists(id, 1);
				}
			}
		}
		liste.clear();
	}

	@Override
	public String icona() {
		return "skin3d";
	}
}
