package com.voltixclient.moduli.hud;

import com.voltixclient.core.Testi;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.modulo.ModuloTestoHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Item Counter: conta alcuni oggetti del TUO inventario (frecce, mele d'oro,
 * perle e blocchi). Sono cose che puoi già vedere aprendo l'inventario:
 * qui le vedi solo più in fretta.
 */
public class ContatoreOggettiModulo extends ModuloTestoHud {
	private final ImpBooleana frecce = aggiungi(new ImpBooleana("conta_frecce", true));
	private final ImpBooleana mele = aggiungi(new ImpBooleana("conta_mele", true));
	private final ImpBooleana perle = aggiungi(new ImpBooleana("conta_perle", true));
	private final ImpBooleana blocchi = aggiungi(new ImpBooleana("conta_blocchi", true));
	private final ImpBooleana nascondiZero = aggiungi(new ImpBooleana("nascondi_zero", false));

	public ContatoreOggettiModulo() {
		super("contatore_oggetti", false, 0.005, 0.62);
	}

	/** Quanti oggetti di quel tipo ci sono nell'inventario (null = conta tutti i blocchi). */
	static int conta(Item cercato) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) {
			return 0;
		}
		int totale = 0;
		for (ItemStack s : mc.player.inventory.main) {
			if (s == null || s.getItem() == null) {
				continue;
			}
			if (cercato == null ? s.getItem() instanceof BlockItem : s.getItem() == cercato) {
				totale += s.count;
			}
		}
		return totale;
	}

	private void riga(List<String[]> righe, boolean anteprima, ImpBooleana attiva, String chiave, Item oggetto, int esempio) {
		if (!attiva.attiva()) {
			return;
		}
		int n = anteprima && MinecraftClient.getInstance().player == null ? esempio : conta(oggetto);
		if (n > 0 || !nascondiZero.attiva() || anteprima) {
			righe.add(new String[]{Testi.t(chiave), String.valueOf(n)});
		}
	}

	@Override
	protected List<String[]> righe(boolean anteprima) {
		List<String[]> righe = new ArrayList<>();
		riga(righe, anteprima, frecce, "voltix.conta.frecce", Items.ARROW, 64);
		riga(righe, anteprima, mele, "voltix.conta.mele", Items.GOLDEN_APPLE, 6);
		riga(righe, anteprima, perle, "voltix.conta.perle", Items.ENDER_PEARL, 3);
		riga(righe, anteprima, blocchi, "voltix.conta.blocchi", null, 128);
		return righe;
	}

	@Override
	public String icona() {
		return "contatore";
	}
}
