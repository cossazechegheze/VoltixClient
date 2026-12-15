package com.voltixclient.moduli.hud;

import com.voltixclient.core.Testi;
import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.modulo.ModuloTestoHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

import java.util.Collections;
import java.util.List;

/**
 * Combo Counter HUD: conta quanti colpi di fila hai dato senza essere colpito.
 * Usiamo solo cose che il gioco ti mostra già: quando un nemico diventa rosso
 * (è stato colpito) subito dopo il tuo attacco, il contatore sale; quando
 * diventi rosso tu, torna a zero.
 */
public class ComboModulo extends ModuloTestoHud {
	private final ImpNumero azzeraDopo = aggiungi(new ImpNumero("azzera_secondi", 3, 1, 10, 1));

	private static LivingEntity bersaglio = null;
	private static int tickAttacco = 0;
	private int combo = 0;
	private int bersaglioRossoPrima = 0;
	private int ioRossoPrima = 0;
	private int tickSenzaColpi = 0;

	public ComboModulo() {
		super("combo", false, 0.45, 0.70);
	}

	/** Chiamato dal mixin quando attacchi qualcosa. */
	public static void attacco(Entity colpito) {
		if (colpito instanceof LivingEntity) {
			bersaglio = (LivingEntity) colpito;
			tickAttacco = 0;
		}
	}

	@Override
	public void tick() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) {
			combo = 0;
			return;
		}
		// Sono stato colpito? Allora la combo finisce.
		if (mc.player.hurtTime > 0 && ioRossoPrima == 0) {
			combo = 0;
		}
		ioRossoPrima = mc.player.hurtTime;
		// Il nemico che ho appena attaccato è diventato rosso? Colpo valido!
		if (bersaglio != null) {
			tickAttacco++;
			if (bersaglio.hurtTime > 0 && bersaglioRossoPrima == 0 && tickAttacco <= 5) {
				combo++;
				tickSenzaColpi = 0;
			}
			bersaglioRossoPrima = bersaglio.hurtTime;
			if (tickAttacco > 20 || bersaglio.removed) {
				bersaglio = null;
				bersaglioRossoPrima = 0;
			}
		}
		if (++tickSenzaColpi > azzeraDopo.intero() * 20) {
			combo = 0;
		}
	}

	@Override
	protected List<String[]> righe(boolean anteprima) {
		int n = anteprima && combo == 0 ? 3 : combo;
		return Collections.singletonList(new String[]{Testi.t("voltix.combo"), String.valueOf(n)});
	}

	@Override
	public String icona() {
		return "combo";
	}
}
