package com.voltixclient.moduli.hud;

import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.modulo.ModuloHud;
import com.voltixclient.core.modulo.ModuloTestoHud;
import com.voltixclient.core.render.RenderBackend;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;

import java.util.ArrayList;
import java.util.List;

/** Mostra gli effetti attivi (pozioni) con il tempo che manca. */
public class PozioniModulo extends ModuloHud {
	private static final int RIGA = 22;
	private static final String TEXTURE = "minecraft:textures/gui/container/inventory.png";

	private final ImpBooleana icone = aggiungi(new ImpBooleana("icone", true));

	public PozioniModulo() {
		super("pozioni", true, 0.86, 0.30);
	}

	/** Una riga già pronta da disegnare. */
	private static final class Riga {
		final String nome;
		final String durata;
		final int icona; // -1 se l'effetto non ha icona

		Riga(String nome, String durata, int icona) {
			this.nome = nome;
			this.durata = durata;
			this.icona = icona;
		}
	}

	private static String romano(int livello) {
		String[] numeri = {"", " II", " III", " IV", " V", " VI", " VII", " VIII", " IX", " X"};
		return livello >= 0 && livello < numeri.length ? numeri[livello] : " " + (livello + 1);
	}

	private List<Riga> righe(boolean anteprima) {
		List<Riga> righe = new ArrayList<>();
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null) {
			for (StatusEffectInstance e : mc.player.getStatusEffectInstances()) {
				StatusEffect tipo = StatusEffect.STATUS_EFFECTS[e.getEffectId()];
				if (tipo == null) {
					continue;
				}
				String nome = I18n.translate(tipo.getTranslationKey()) + romano(e.getAmplifier());
				righe.add(new Riga(nome, StatusEffect.getFormattedDuration(e), tipo.hasIcon() ? tipo.getIconLevel() : -1));
			}
		}
		if (righe.isEmpty() && anteprima) {
			righe.add(new Riga(I18n.translate("potion.moveSpeed") + " II", "1:30", 0));
			righe.add(new Riga(I18n.translate("potion.fireResistance"), "8:00", 15));
		}
		return righe;
	}

	@Override
	public int larghezza(RenderBackend r) {
		int max = 40;
		for (Riga riga : righe(true)) {
			max = Math.max(max, r.larghezzaTesto(riga.nome));
		}
		return (icone.attiva() ? 22 : 4) + max + 4;
	}

	@Override
	public int altezza(RenderBackend r) {
		return 2 + Math.max(1, righe(true).size()) * RIGA;
	}

	@Override
	public void disegna(RenderBackend r, boolean anteprima) {
		List<Riga> righe = righe(anteprima);
		if (righe.isEmpty()) {
			return; // nessun effetto: non disegniamo niente
		}
		ModuloTestoHud.disegnaSfondo(r, larghezza(r), altezza(r));
		boolean ombra = ModuloTestoHud.stile.ombraTesto.attiva();
		int y = 2;
		for (Riga riga : righe) {
			int xTesto = 4;
			if (icone.attiva()) {
				if (riga.icona >= 0) {
					// Le icone degli effetti sono quadrati 18x18 nella texture dell'inventario.
					int u = riga.icona % 8 * 18;
					int v = 198 + riga.icona / 8 * 18;
					r.immagineParziale(TEXTURE, 3, y + 1, 18, 18, u, v, 18, 18, 256, 256, Colori.BIANCO);
				}
				xTesto = 24;
			}
			r.testo(riga.nome, xTesto, y + 2, ModuloTestoHud.stile.coloreTesto.colore(), ombra);
			r.testo(riga.durata, xTesto, y + 11, Colori.accento(), ombra);
			y += RIGA;
		}
	}

	@Override
	public String icona() {
		return "pozioni";
	}
}
