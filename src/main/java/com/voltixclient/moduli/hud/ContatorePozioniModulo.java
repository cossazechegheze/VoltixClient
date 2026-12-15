package com.voltixclient.moduli.hud;

import com.voltixclient.core.Testi;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.modulo.ModuloTestoHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PotionItem;

import java.util.Collections;
import java.util.List;

/** Potion Counter: conta le pozioni di cura (Cura istantanea) nel tuo inventario. */
public class ContatorePozioniModulo extends ModuloTestoHud {
	private final ImpBooleana soloLanciabili = aggiungi(new ImpBooleana("solo_lanciabili", true));

	public ContatorePozioniModulo() {
		super("contatore_pozioni", false, 0.005, 0.82);
	}

	private int conta() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) {
			return 0;
		}
		int totale = 0;
		for (ItemStack s : mc.player.inventory.main) {
			if (s == null || !(s.getItem() instanceof PotionItem)) {
				continue;
			}
			if (soloLanciabili.attiva() && !PotionItem.isThrowable(s.getData())) {
				continue;
			}
			List<StatusEffectInstance> effetti = ((PotionItem) s.getItem()).getCustomPotionEffects(s);
			if (effetti == null) {
				continue;
			}
			for (StatusEffectInstance e : effetti) {
				if (e.getEffectId() == StatusEffect.INSTANT_HEALTH.id) {
					totale += s.count;
					break;
				}
			}
		}
		return totale;
	}

	@Override
	protected List<String[]> righe(boolean anteprima) {
		int n = anteprima && MinecraftClient.getInstance().player == null ? 8 : conta();
		return Collections.singletonList(new String[]{Testi.t("voltix.conta.pozioni"), String.valueOf(n)});
	}

	@Override
	public String icona() {
		return "pozione_lucente";
	}
}
