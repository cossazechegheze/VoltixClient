package com.voltixclient.moduli.utilita;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.platform.GlStateManager;
import com.voltixclient.VoltixClient;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Waypoints: segna dei punti nel mondo (es. "Casa", "Miniera") e vedi
 * nome e distanza anche da lontano, con un fascio di luce colorato.
 *
 *  - premi B (tasto modificabile) per aggiungere un punto dove sei;
 *  - premi Shift + B per togliere il punto più vicino (entro 5 blocchi).
 *
 * I punti sono salvati in config/voltixclient/waypoints.json, divisi per
 * server (o mondo in giocatore singolo) e per dimensione (mondo, Nether, End).
 * Su Hypixel questa mod è bloccata dalle regole dei server.
 */
public class WaypointsModulo extends Modulo {
	/** Un punto salvato. */
	public static final class Punto {
		public String nome;
		public int x;
		public int y;
		public int z;
		public int dimensione;
		public int colore;
	}

	private static final int[] COLORI = {0xFF38BDF8, 0xFFF87171, 0xFF4ADE80, 0xFFFACC15, 0xFFC084FC, 0xFFFB923C};
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final ImpBooleana fascio = aggiungi(new ImpBooleana("fascio", true));
	private final ImpBooleana distanza = aggiungi(new ImpBooleana("mostra_distanza", true));
	private final ImpNumero massima = aggiungi(new ImpNumero("distanza_massima", 1000, 50, 5000, 50));

	private Map<String, List<Punto>> tutti = null;
	private File file;
	private boolean tastoPrima = false;

	public WaypointsModulo() {
		super("waypoints", Categoria.UTILITA, false);
	}

	// ------------------------------------------------------------------
	// Salvataggio
	// ------------------------------------------------------------------

	private Map<String, List<Punto>> tutti() {
		if (tutti == null) {
			file = new File(MinecraftClient.getInstance().runDirectory, "config/voltixclient/waypoints.json");
			tutti = new HashMap<>();
			if (file.exists()) {
				try (Reader r = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
					Type tipo = new TypeToken<Map<String, List<Punto>>>() { }.getType();
					Map<String, List<Punto>> letti = GSON.fromJson(r, tipo);
					if (letti != null) {
						tutti = letti;
					}
				} catch (Exception e) {
					VoltixClient.LOG.warn("waypoints.json illeggibile: riparto da zero");
				}
			}
		}
		return tutti;
	}

	private void salva() {
		try {
			file.getParentFile().mkdirs();
			try (Writer w = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
				GSON.toJson(tutti, w);
			}
		} catch (Exception e) {
			VoltixClient.LOG.warn("Impossibile salvare i waypoints");
		}
	}

	/** Il nome del "posto" dove siamo: indirizzo del server o nome del mondo. */
	private static String chiaveMondo() {
		MinecraftClient mc = MinecraftClient.getInstance();
		ServerInfo s = mc.getCurrentServerEntry();
		if (s != null) {
			return "server:" + s.address.toLowerCase();
		}
		if (mc.getServer() != null) {
			return "mondo:" + mc.getServer().getLevelName();
		}
		return "altro";
	}

	/** I punti del mondo e della dimensione in cui siamo. */
	public List<Punto> puntiQui() {
		MinecraftClient mc = MinecraftClient.getInstance();
		List<Punto> risultato = new ArrayList<>();
		if (mc.world == null) {
			return risultato;
		}
		List<Punto> lista = tutti().get(chiaveMondo());
		if (lista != null) {
			int dim = mc.world.dimension.getType();
			for (Punto p : lista) {
				if (p.dimensione == dim) {
					risultato.add(p);
				}
			}
		}
		return risultato;
	}

	// ------------------------------------------------------------------
	// Tasti
	// ------------------------------------------------------------------

	@Override
	public void tick() {
		MinecraftClient mc = MinecraftClient.getInstance();
		int codice = VoltixClient.get().tasti.waypoint;
		boolean tasto = mc.currentScreen == null && mc.player != null && codice > 0 && Keyboard.isKeyDown(codice);
		if (tasto && !tastoPrima) {
			boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
			if (shift) {
				togliVicino();
			} else {
				aggiungiQui();
			}
		}
		tastoPrima = tasto;
	}

	private void aggiungiQui() {
		MinecraftClient mc = MinecraftClient.getInstance();
		List<Punto> lista = tutti().computeIfAbsent(chiaveMondo(), k -> new ArrayList<>());
		Punto p = new Punto();
		p.x = (int) Math.floor(mc.player.x);
		p.y = (int) Math.floor(mc.player.y);
		p.z = (int) Math.floor(mc.player.z);
		p.dimensione = mc.world.dimension.getType();
		p.colore = COLORI[lista.size() % COLORI.length];
		p.nome = "Punto " + (lista.size() + 1);
		lista.add(p);
		salva();
		VoltixClient.get().messaggio("voltix.waypoint.aggiunto", p.nome, p.x + " " + p.y + " " + p.z);
	}

	private void togliVicino() {
		MinecraftClient mc = MinecraftClient.getInstance();
		List<Punto> lista = tutti().get(chiaveMondo());
		if (lista == null) {
			return;
		}
		Punto vicino = null;
		double migliore = 25; // 5 blocchi al quadrato
		for (Punto p : lista) {
			double d = mc.player.squaredDistanceTo(p.x + 0.5, p.y, p.z + 0.5);
			if (d < migliore && p.dimensione == mc.world.dimension.getType()) {
				migliore = d;
				vicino = p;
			}
		}
		if (vicino != null) {
			lista.remove(vicino);
			salva();
			VoltixClient.get().messaggio("voltix.waypoint.tolto", vicino.nome);
		}
	}

	// ------------------------------------------------------------------
	// Disegno nel mondo (chiamato da un mixin mentre il gioco disegna il mondo)
	// ------------------------------------------------------------------

	public void disegnaNelMondo(float tickDelta) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) {
			return;
		}
		EntityRenderDispatcher d = mc.getEntityRenderManager();
		for (Punto p : puntiQui()) {
			double dx = p.x + 0.5 - d.cameraX;
			double dy = p.y - d.cameraY;
			double dz = p.z + 0.5 - d.cameraZ;
			double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (dist > massima.valore()) {
				continue;
			}
			if (fascio.attiva()) {
				disegnaFascio(dx, dy, dz, p.colore);
			}
			// L'etichetta la avviciniamo se il punto è lontano (così resta leggibile).
			double vicino = Math.min(dist, 12);
			double f = dist == 0 ? 0 : vicino / dist;
			String testo = p.nome + (distanza.attiva() ? " §7(" + (int) dist + " m)" : "");
			disegnaEtichetta(testo, dx * f, dy * f + 1.5 * f, dz * f, p.colore, d);
		}
	}

	private static void disegnaFascio(double x, double y, double z, int colore) {
		float r = (colore >> 16 & 0xFF) / 255f;
		float g = (colore >> 8 & 0xFF) / 255f;
		float b = (colore & 0xFF) / 255f;
		GlStateManager.disableTexture();
		GlStateManager.disableLighting();
		GlStateManager.enableBlend();
		GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GlStateManager.disableCull();
		GlStateManager.depthMask(false);
		Tessellator t = Tessellator.getInstance();
		BufferBuilder bb = t.getBuffer();
		bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR);
		double l = 0.15;
		double basso = y;
		double alto = y + 256;
		// due "fogli" incrociati: si vedono da ogni lato
		bb.vertex(x - l, basso, z).color(r, g, b, 0.35f).next();
		bb.vertex(x + l, basso, z).color(r, g, b, 0.35f).next();
		bb.vertex(x + l, alto, z).color(r, g, b, 0f).next();
		bb.vertex(x - l, alto, z).color(r, g, b, 0f).next();
		bb.vertex(x, basso, z - l).color(r, g, b, 0.35f).next();
		bb.vertex(x, basso, z + l).color(r, g, b, 0.35f).next();
		bb.vertex(x, alto, z + l).color(r, g, b, 0f).next();
		bb.vertex(x, alto, z - l).color(r, g, b, 0f).next();
		t.draw();
		GlStateManager.depthMask(true);
		GlStateManager.enableCull();
		GlStateManager.enableTexture();
	}

	private static void disegnaEtichetta(String testo, double x, double y, double z, int colore, EntityRenderDispatcher d) {
		TextRenderer font = MinecraftClient.getInstance().textRenderer;
		float scala = 0.025f;
		GlStateManager.pushMatrix();
		GlStateManager.translate((float) x, (float) y, (float) z);
		GL11.glNormal3f(0f, 1f, 0f);
		GlStateManager.rotate(-d.yaw, 0f, 1f, 0f);
		GlStateManager.rotate(d.pitch, 1f, 0f, 0f);
		GlStateManager.scale(-scala, -scala, scala);
		GlStateManager.disableLighting();
		GlStateManager.depthMask(false);
		GlStateManager.disableDepthTest(); // il nome si vede anche dietro ai blocchi
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		int mezza = font.getStringWidth(testo) / 2;
		GlStateManager.disableTexture();
		Tessellator t = Tessellator.getInstance();
		BufferBuilder bb = t.getBuffer();
		bb.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR);
		bb.vertex(-mezza - 3, -3, 0).color(0.04f, 0.07f, 0.13f, 0.6f).next();
		bb.vertex(-mezza - 3, 10, 0).color(0.04f, 0.07f, 0.13f, 0.6f).next();
		bb.vertex(mezza + 3, 10, 0).color(0.04f, 0.07f, 0.13f, 0.6f).next();
		bb.vertex(mezza + 3, -3, 0).color(0.04f, 0.07f, 0.13f, 0.6f).next();
		t.draw();
		GlStateManager.enableTexture();
		font.draw(testo, -mezza, 0, colore | 0xFF000000);
		GlStateManager.enableDepthTest();
		GlStateManager.depthMask(true);
		GlStateManager.disableBlend();
		GlStateManager.color(1f, 1f, 1f, 1f);
		GlStateManager.popMatrix();
	}

	@Override
	public String icona() {
		return "waypoint";
	}
}
