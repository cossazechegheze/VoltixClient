package com.voltixclient.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.render.RenderBackend;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.EXTFramebufferObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * RenderBackend per Minecraft 1.8.9.
 *
 * Usa le classi del gioco: GlStateManager (lo stato di OpenGL), Tessellator e
 * BufferBuilder (per mandare i vertici alla scheda video) e TextRenderer (il testo).
 */
public class Render189 implements RenderBackend {
	/** Quanti segmenti usiamo per ogni angolo arrotondato (più = più liscio). */
	private static final int SEGMENTI_ANGOLO = 8;

	private final Map<String, Identifier> immagini = new HashMap<>();
	/** Le texture a cui abbiamo già preparato le "mipmap" (copie rimpicciolite, per immagini morbide). */
	private final Set<Integer> conMipmap = new HashSet<>();

	// Per il ritaglio teniamo traccia di spostamenti e scala che abbiamo applicato.
	private double tx = 0;
	private double ty = 0;
	private double s = 1;
	private double pixelPerUnita = 1;
	/** Trasparenza applicata a tutto (per le dissolvenze dei menu): 1 = normale. */
	private double alfaGlobale = 1;
	private final Deque<double[]> pilaTrasformazioni = new ArrayDeque<>();
	private final Deque<int[]> pilaRitagli = new ArrayDeque<>();

	private static MinecraftClient mc() {
		return MinecraftClient.getInstance();
	}

	private static TextRenderer font() {
		return mc().textRenderer;
	}

	// ------------------------------------------------------------------
	// Preparazione di OpenGL
	// ------------------------------------------------------------------

	/** Prepara OpenGL per disegnare forme colorate (senza texture). */
	private static void inizioForme() {
		GlStateManager.enableBlend();
		GlStateManager.disableTexture();
		GlStateManager.disableAlphaTest(); // se no i colori molto trasparenti spariscono
		GlStateManager.disableCull();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0); // trasparenza normale
		GlStateManager.shadeModel(GL11.GL_SMOOTH);         // sfumature tra i vertici
	}

	private static void fineForme() {
		GlStateManager.shadeModel(GL11.GL_FLAT);
		GlStateManager.enableAlphaTest();
		GlStateManager.enableTexture();
		GlStateManager.color(1, 1, 1, 1);
	}

	private BufferBuilder vertice(BufferBuilder b, double x, double y, int c) {
		int a = (int) Math.round(Colori.alfa(c) * alfaGlobale);
		b.vertex(x, y, 0).color(Colori.rosso(c), Colori.verde(c), Colori.blu(c), a).next();
		return b;
	}

	// ------------------------------------------------------------------
	// Forme
	// ------------------------------------------------------------------

	@Override
	public void rettangolo(double x, double y, double l, double a, int c) {
		gradienteVerticale(x, y, l, a, c, c);
	}

	@Override
	public void gradienteVerticale(double x, double y, double l, double a, int c1, int c2) {
		if (l <= 0 || a <= 0) {
			return;
		}
		inizioForme();
		Tessellator t = Tessellator.getInstance();
		BufferBuilder b = t.getBuffer();
		b.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR);
		vertice(b, x + l, y, c1);
		vertice(b, x, y, c1);
		vertice(b, x, y + a, c2);
		vertice(b, x + l, y + a, c2);
		t.draw();
		fineForme();
	}

	@Override
	public void gradienteOrizzontale(double x, double y, double l, double a, int c1, int c2) {
		if (l <= 0 || a <= 0) {
			return;
		}
		inizioForme();
		Tessellator t = Tessellator.getInstance();
		BufferBuilder b = t.getBuffer();
		b.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR);
		vertice(b, x + l, y, c2);
		vertice(b, x, y, c1);
		vertice(b, x, y + a, c1);
		vertice(b, x + l, y + a, c2);
		t.draw();
		fineForme();
	}

	/**
	 * Calcola i punti del contorno di un rettangolo arrotondato, in senso orario,
	 * partendo dall'angolo in alto a sinistra. Ogni angolo ha lo stesso numero
	 * di punti, così due contorni (interno ed esterno) si possono "cucire".
	 */
	private static List<double[]> contorno(double x, double y, double l, double a, double r) {
		r = Math.max(0, Math.min(r, Math.min(l, a) / 2));
		List<double[]> punti = new ArrayList<>();
		// centri degli angoli: alto-sx, alto-dx, basso-dx, basso-sx
		double[][] centri = {{x + r, y + r}, {x + l - r, y + r}, {x + l - r, y + a - r}, {x + r, y + a - r}};
		for (int angolo = 0; angolo < 4; angolo++) {
			double inizio = Math.PI + angolo * Math.PI / 2;
			for (int i = 0; i <= SEGMENTI_ANGOLO; i++) {
				double ang = inizio + (Math.PI / 2) * i / SEGMENTI_ANGOLO;
				punti.add(new double[]{centri[angolo][0] + Math.cos(ang) * r, centri[angolo][1] + Math.sin(ang) * r});
			}
		}
		return punti;
	}

	@Override
	public void rettangoloArrotondato(double x, double y, double l, double a, double r, int c) {
		if (l <= 0 || a <= 0 || Colori.alfa(c) == 0) {
			return;
		}
		if (r <= 0.5) {
			rettangolo(x, y, l, a, c);
			return;
		}
		inizioForme();
		Tessellator t = Tessellator.getInstance();
		BufferBuilder b = t.getBuffer();
		b.begin(GL11.GL_TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
		vertice(b, x + l / 2, y + a / 2, c); // centro del "ventaglio"
		List<double[]> punti = contorno(x, y, l, a, r);
		for (double[] p : punti) {
			vertice(b, p[0], p[1], c);
		}
		vertice(b, punti.get(0)[0], punti.get(0)[1], c); // chiude la forma
		t.draw();
		fineForme();
	}

	/** Cuce due contorni con una striscia di triangoli (per bordi e aloni). */
	private void striscia(List<double[]> esterno, List<double[]> interno, int cEsterno, int cInterno) {
		inizioForme();
		Tessellator t = Tessellator.getInstance();
		BufferBuilder b = t.getBuffer();
		b.begin(GL11.GL_TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
		for (int i = 0; i <= esterno.size(); i++) {
			double[] e = esterno.get(i % esterno.size());
			double[] n = interno.get(i % interno.size());
			vertice(b, e[0], e[1], cEsterno);
			vertice(b, n[0], n[1], cInterno);
		}
		t.draw();
		fineForme();
	}

	@Override
	public void bordoArrotondato(double x, double y, double l, double a, double r, double sp, int c) {
		if (l <= 0 || a <= 0 || Colori.alfa(c) == 0) {
			return;
		}
		List<double[]> esterno = contorno(x, y, l, a, r);
		List<double[]> interno = contorno(x + sp, y + sp, l - 2 * sp, a - 2 * sp, Math.max(0, r - sp));
		striscia(esterno, interno, c, c);
	}

	@Override
	public void alone(double x, double y, double l, double a, double r, double ampiezza, int c) {
		if (ampiezza <= 0 || Colori.alfa(c) == 0) {
			return;
		}
		// Dal bordo (colore pieno) verso l'esterno (trasparente): una sfumatura morbida.
		List<double[]> interno = contorno(x, y, l, a, r);
		List<double[]> esterno = contorno(x - ampiezza, y - ampiezza, l + 2 * ampiezza, a + 2 * ampiezza, r + ampiezza);
		striscia(esterno, interno, Colori.conAlfa(c, 0), c);
	}

	@Override
	public void cerchio(double cx, double cy, double raggio, int c) {
		rettangoloArrotondato(cx - raggio, cy - raggio, raggio * 2, raggio * 2, raggio, c);
	}

	@Override
	public void linea(double x1, double y1, double x2, double y2, double sp, int c) {
		double dx = x2 - x1;
		double dy = y2 - y1;
		double lunghezza = Math.sqrt(dx * dx + dy * dy);
		if (lunghezza == 0) {
			return;
		}
		// Vettore perpendicolare lungo metà spessore
		double px = -dy / lunghezza * sp / 2;
		double py = dx / lunghezza * sp / 2;
		inizioForme();
		Tessellator t = Tessellator.getInstance();
		BufferBuilder b = t.getBuffer();
		b.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR);
		vertice(b, x1 + px, y1 + py, c);
		vertice(b, x2 + px, y2 + py, c);
		vertice(b, x2 - px, y2 - py, c);
		vertice(b, x1 - px, y1 - py, c);
		t.draw();
		fineForme();
	}

	// ------------------------------------------------------------------
	// Testo
	// ------------------------------------------------------------------

	@Override
	public int testo(String testo, double x, double y, int c, boolean ombra) {
		c = Colori.moltiplicaAlfa(c, alfaGlobale);
		// Il font di Minecraft considera "pieno" un colore con alfa quasi zero:
		// se è troppo trasparente non lo disegniamo proprio.
		if (Colori.alfa(c) < 8) {
			return font().getStringWidth(testo);
		}
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		return font().draw(testo, (float) x, (float) y, c, ombra);
	}

	@Override
	public void testoScalato(String testo, double x, double y, double scala, int c, boolean ombra) {
		salva();
		sposta(x, y);
		scala(scala);
		testo(testo, 0, 0, c, ombra);
		ripristina();
	}

	@Override
	public int larghezzaTesto(String testo) {
		return font().getStringWidth(testo);
	}

	@Override
	public int altezzaTesto() {
		return font().fontHeight;
	}

	@Override
	public String accorcia(String testo, int larghezza) {
		if (font().getStringWidth(testo) <= larghezza) {
			return testo;
		}
		return font().trimToWidth(testo, Math.max(0, larghezza - font().getStringWidth("..."))) + "...";
	}

	// ------------------------------------------------------------------
	// Immagini
	// ------------------------------------------------------------------

	private Identifier identificatore(String risorsa) {
		Identifier id = immagini.get(risorsa);
		if (id == null) {
			id = new Identifier(risorsa);
			immagini.put(risorsa, id);
		}
		return id;
	}

	@Override
	public void immagine(String risorsa, double x, double y, double l, double a, int c) {
		immagineParziale(risorsa, x, y, l, a, 0, 0, 1, 1, 1, 1, c);
	}

	/** Crea le mipmap della texture attiva (una volta sola). Falso se la scheda video non può. */
	private boolean preparaMipmap(int id) {
		if (conMipmap.contains(id)) {
			return true;
		}
		try {
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 8);
			if (GLContext.getCapabilities().OpenGL30) {
				GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
			} else if (GLContext.getCapabilities().GL_EXT_framebuffer_object) {
				EXTFramebufferObject.glGenerateMipmapEXT(GL11.GL_TEXTURE_2D);
			} else {
				GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
				return false;
			}
			conMipmap.add(id);
			return true;
		} catch (RuntimeException e) {
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
			return false;
		}
	}

	@Override
	public void immagineParziale(String risorsa, double x, double y, double l, double a,
	                             double u, double v, double lu, double av, double tl, double ta, int c) {
		mc().getTextureManager().bindTexture(identificatore(risorsa));
		if (risorsa.startsWith("voltixclient:")) {
			// Le nostre immagini sono grandi: le rimpiccioliamo in modo morbido (LINEAR).
			// Con le mipmap anche un'immagine molto rimpicciolita (logo, scritte) resta liscia.
			int id = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
			boolean mip = preparaMipmap(id);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, mip ? GL11.GL_LINEAR_MIPMAP_LINEAR : GL11.GL_LINEAR);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		}
		GlStateManager.enableBlend();
		GlStateManager.enableTexture();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		GlStateManager.color(Colori.rosso(c) / 255f, Colori.verde(c) / 255f, Colori.blu(c) / 255f, (float) (Colori.alfa(c) / 255f * alfaGlobale));
		double u1 = u / tl;
		double v1 = v / ta;
		double u2 = (u + lu) / tl;
		double v2 = (v + av) / ta;
		Tessellator t = Tessellator.getInstance();
		BufferBuilder b = t.getBuffer();
		b.begin(GL11.GL_QUADS, VertexFormats.POSITION_TEXTURE);
		b.vertex(x, y + a, 0).texture(u1, v2).next();
		b.vertex(x + l, y + a, 0).texture(u2, v2).next();
		b.vertex(x + l, y, 0).texture(u2, v1).next();
		b.vertex(x, y, 0).texture(u1, v1).next();
		t.draw();
		GlStateManager.color(1, 1, 1, 1);
	}

	// ------------------------------------------------------------------
	// Ritaglio (scissor) e trasformazioni
	// ------------------------------------------------------------------

	@Override
	public void inizioRitaglio(double x, double y, double l, double a) {
		// Da coordinate dell'interfaccia a pixel veri dello schermo.
		int rx = (int) Math.floor((x * s + tx) * pixelPerUnita);
		int ry = (int) Math.floor((y * s + ty) * pixelPerUnita);
		int rl = (int) Math.ceil(l * s * pixelPerUnita);
		int ra = (int) Math.ceil(a * s * pixelPerUnita);
		int[] nuovo = {rx, ry, rx + rl, ry + ra};
		if (!pilaRitagli.isEmpty()) {
			// Un ritaglio dentro un altro: teniamo solo la parte in comune.
			int[] p = pilaRitagli.peek();
			nuovo = new int[]{Math.max(nuovo[0], p[0]), Math.max(nuovo[1], p[1]), Math.min(nuovo[2], p[2]), Math.min(nuovo[3], p[3])};
		}
		pilaRitagli.push(nuovo);
		applicaRitaglio(nuovo);
	}

	private static void applicaRitaglio(int[] r) {
		int altezzaSchermo = mc().height;
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		// OpenGL conta la Y dal basso, Minecraft dall'alto: per questo la "giriamo".
		GL11.glScissor(r[0], altezzaSchermo - r[3], Math.max(0, r[2] - r[0]), Math.max(0, r[3] - r[1]));
	}

	@Override
	public void fineRitaglio() {
		pilaRitagli.poll();
		if (pilaRitagli.isEmpty()) {
			GL11.glDisable(GL11.GL_SCISSOR_TEST);
		} else {
			applicaRitaglio(pilaRitagli.peek());
		}
	}

	@Override
	public void salva() {
		GlStateManager.pushMatrix();
		pilaTrasformazioni.push(new double[]{tx, ty, s});
	}

	@Override
	public void ripristina() {
		GlStateManager.popMatrix();
		double[] t = pilaTrasformazioni.poll();
		if (t != null) {
			tx = t[0];
			ty = t[1];
			s = t[2];
		}
	}

	@Override
	public void sposta(double x, double y) {
		GlStateManager.translate(x, y, 0);
		tx += x * s;
		ty += y * s;
	}

	@Override
	public void scala(double fattore) {
		GlStateManager.scale(fattore, fattore, 1);
		s *= fattore;
	}

	@Override
	public void impostaAlfaGlobale(double alfa) {
		this.alfaGlobale = Math.max(0, Math.min(1, alfa));
	}

	@Override
	public void impostaPixelPerUnita(double fattore) {
		this.pixelPerUnita = fattore;
		this.alfaGlobale = 1;
		this.tx = 0;
		this.ty = 0;
		this.s = 1;
		pilaTrasformazioni.clear();
	}
}
