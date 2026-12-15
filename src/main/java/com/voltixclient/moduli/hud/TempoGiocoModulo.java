package com.voltixclient.moduli.hud;

import com.voltixclient.core.Testi;
import com.voltixclient.core.impostazioni.ImpModalita;
import com.voltixclient.core.modulo.ModuloTestoHud;
import net.minecraft.client.MinecraftClient;

import java.util.Collections;
import java.util.List;

/** Playtime HUD: da quanto tempo stai giocando (da quando hai aperto il gioco o sei entrato nel mondo). */
public class TempoGiocoModulo extends ModuloTestoHud {
	private static final long AVVIO = System.currentTimeMillis();
	private final ImpModalita da = aggiungi(new ImpModalita("conta_da", "mondo", "mondo", "avvio"));
	private long ingressoMondo = 0;
	private boolean eraInMondo = false;

	public TempoGiocoModulo() {
		super("tempo_gioco", false, 0.90, 0.08);
	}

	@Override
	public void tick() {
		boolean inMondo = MinecraftClient.getInstance().world != null;
		if (inMondo && !eraInMondo) {
			ingressoMondo = System.currentTimeMillis();
		}
		eraInMondo = inMondo;
	}

	/** 3725 secondi → "1:02:05" */
	static String durata(long ms) {
		long s = ms / 1000;
		long ore = s / 3600;
		long minuti = s / 60 % 60;
		long secondi = s % 60;
		return ore > 0 ? String.format("%d:%02d:%02d", ore, minuti, secondi) : String.format("%d:%02d", minuti, secondi);
	}

	@Override
	protected List<String[]> righe(boolean anteprima) {
		long inizio = da.is("avvio") || ingressoMondo == 0 ? AVVIO : ingressoMondo;
		return Collections.singletonList(new String[]{Testi.t("voltix.tempo"), durata(System.currentTimeMillis() - inizio)});
	}

	@Override
	public String icona() {
		return "clessidra";
	}
}
