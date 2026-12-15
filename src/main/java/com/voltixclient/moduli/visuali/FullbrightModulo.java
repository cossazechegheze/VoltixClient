package com.voltixclient.moduli.visuali;

import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;
import net.minecraft.client.MinecraftClient;

/**
 * Luminosità massima: alza la "gamma" del gioco (come la luminosità
 * nelle opzioni, ma molto di più). Quando lo spegni torna come prima.
 */
public class FullbrightModulo extends Modulo {
	private static final float GAMMA_FULLBRIGHT = 16f;
	private float gammaPrima = 0.5f;

	public FullbrightModulo() {
		super("fullbright", Categoria.VISUALI, false);
	}

	@Override
	protected void allAttivazione() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.options != null && mc.options.gamma < GAMMA_FULLBRIGHT) {
			gammaPrima = mc.options.gamma;
		}
	}

	@Override
	public void tick() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.options != null) {
			mc.options.gamma = GAMMA_FULLBRIGHT;
		}
	}

	@Override
	protected void allaDisattivazione() {
		ripristinaGamma();
	}

	/** Rimette la luminosità normale (anche alla chiusura del gioco, per non salvarla nelle opzioni). */
	public void ripristinaGamma() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.options != null && mc.options.gamma >= GAMMA_FULLBRIGHT) {
			mc.options.gamma = gammaPrima;
		}
	}

	@Override
	public String icona() {
		return "fullbright";
	}
}
