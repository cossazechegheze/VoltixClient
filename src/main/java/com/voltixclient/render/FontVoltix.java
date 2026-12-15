package com.voltixclient.render;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.render.RenderBackend;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Un font "moderno" e morbido per il menu principale (il font di Minecraft è a pixel).
 *
 * Come funziona: all'avvio disegniamo tutte le lettere, una volta sola, in
 * un'immagine grande (un "atlante"), usando il font di Windows Segoe UI.
 * Poi per scrivere una parola disegniamo i pezzetti dell'atlante uno dopo l'altro.
 * Se Segoe UI non c'è, Java usa un font simile.
 */
public final class FontVoltix {
	private static final String CARATTERI =
			" !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~àèéìòùÀÈÉÌÒÙ";
	/** Altezza in pixel delle lettere nell'atlante (più grande = più nitido). */
	private static final int DIMENSIONE = 48;
	private static final int LATO_ATLANTE = 1024;
	private static final String RISORSA = "voltixclient:dinamico/font_menu";

	private static FontVoltix istanza;

	private final int[] x = new int[65536];
	private final int[] y = new int[65536];
	private final int[] l = new int[65536];
	private final boolean[] presente = new boolean[65536];
	private int altezzaRiga;
	private int salita;
	private boolean pronto = false;

	private FontVoltix() {
	}

	public static FontVoltix get() {
		if (istanza == null) {
			istanza = new FontVoltix();
			istanza.prepara();
		}
		return istanza;
	}

	private static Font scegliFont() {
		Set<String> nomi = new HashSet<>(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
		if (nomi.contains("Segoe UI Semibold")) {
			return new Font("Segoe UI Semibold", Font.PLAIN, DIMENSIONE);
		}
		if (nomi.contains("Segoe UI")) {
			return new Font("Segoe UI", Font.BOLD, DIMENSIONE);
		}
		return new Font(Font.SANS_SERIF, Font.BOLD, DIMENSIONE);
	}

	private void prepara() {
		try {
			BufferedImage img = new BufferedImage(LATO_ATLANTE, LATO_ATLANTE, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = img.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
			g.setFont(scegliFont());
			g.setColor(Color.WHITE);
			FontMetrics fm = g.getFontMetrics();
			altezzaRiga = fm.getAscent() + fm.getDescent();
			salita = fm.getAscent();
			int cx = 2;
			int cy = 2;
			for (char c : CARATTERI.toCharArray()) {
				int larg = Math.max(1, fm.charWidth(c));
				if (cx + larg + 4 > LATO_ATLANTE) {
					cx = 2;
					cy += altezzaRiga + 4;
				}
				g.drawString(String.valueOf(c), cx, cy + salita);
				x[c] = cx;
				y[c] = cy;
				l[c] = larg;
				presente[c] = true;
				cx += larg + 4;
			}
			g.dispose();
			NativeImageBackedTexture texture = new NativeImageBackedTexture(img);
			String[] parti = RISORSA.split(":");
			MinecraftClient.getInstance().getTextureManager().loadTexture(new Identifier(parti[0], parti[1]), texture);
			pronto = true;
		} catch (Throwable e) {
			// Se qualcosa va storto useremo il font di Minecraft: mai un crash per una scritta.
			VoltixClient.LOG.warn("Font del menu non disponibile, uso quello di Minecraft");
		}
	}

	/** Larghezza della scritta quando è alta 'altezza' unità. */
	public double larghezza(RenderBackend r, String testo, double altezza) {
		if (!pronto) {
			return r.larghezzaTesto(testo) * altezza / 9.0;
		}
		double scala = altezza / altezzaRiga;
		double tot = 0;
		for (char c : testo.toCharArray()) {
			tot += (presente[c] ? l[c] : l['?']) * scala;
		}
		return tot;
	}

	/** Scrive il testo con l'angolo in alto a sinistra in (px, py), alto 'altezza' unità. */
	public void scrivi(RenderBackend r, String testo, double px, double py, double altezza, int colore) {
		if (!pronto) {
			r.testoScalato(testo, px, py + altezza * 0.1, altezza / 9.0, colore, false);
			return;
		}
		double scala = altezza / altezzaRiga;
		double cx = px;
		for (char c : testo.toCharArray()) {
			char d = presente[c] ? c : '?';
			if (d != ' ') {
				r.immagineParziale(RISORSA, cx, py, l[d] * scala, altezzaRiga * scala,
						x[d], y[d], l[d], altezzaRiga, LATO_ATLANTE, LATO_ATLANTE, colore);
			}
			cx += l[d] * scala;
		}
	}
}
