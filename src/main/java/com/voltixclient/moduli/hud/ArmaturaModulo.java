package com.voltixclient.moduli.hud;

import com.mojang.blaze3d.platform.GlStateManager;
import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.impostazioni.ImpModalita;
import com.voltixclient.core.modulo.ModuloHud;
import com.voltixclient.core.modulo.ModuloTestoHud;
import com.voltixclient.core.render.RenderBackend;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Mostra l'armatura indossata e l'oggetto in mano, con la durabilità rimasta. */
public class ArmaturaModulo extends ModuloHud {
	private static final int RIGA = 18;

	private final ImpModalita disposizione = aggiungi(new ImpModalita("disposizione", "verticale", "verticale", "orizzontale"));
	private final ImpModalita valore = aggiungi(new ImpModalita("valore", "numero", "numero", "percentuale"));
	private final ImpBooleana inMano = aggiungi(new ImpBooleana("in_mano", true));

	public ArmaturaModulo() {
		super("armatura", true, 0.93, 0.62);
	}

	/** Gli oggetti da mostrare: dall'elmo agli stivali, poi quello in mano. */
	private List<ItemStack> oggetti(boolean anteprima) {
		List<ItemStack> lista = new ArrayList<>();
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null) {
			for (int i = 3; i >= 0; i--) {
				ItemStack pezzo = mc.player.inventory.armor[i];
				if (pezzo != null) {
					lista.add(pezzo);
				}
			}
			if (inMano.attiva() && mc.player.inventory.getMainHandStack() != null) {
				lista.add(mc.player.inventory.getMainHandStack());
			}
		}
		if (lista.isEmpty() && anteprima) {
			// Nell'editor dell'HUD mostriamo un esempio, così si vede dove sta.
			lista.add(new ItemStack(Items.DIAMOND_HELMET));
			lista.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
			lista.add(new ItemStack(Items.DIAMOND_LEGGINGS));
			lista.add(new ItemStack(Items.DIAMOND_BOOTS));
			lista.add(new ItemStack(Item.fromBlock(Blocks.STONE)));
		}
		return lista;
	}

	private String testoDurabilita(ItemStack o) {
		if (!o.isDamageable()) {
			return o.count > 1 ? String.valueOf(o.count) : "";
		}
		int rimasta = o.getMaxDamage() - o.getDamage();
		if (valore.is("percentuale")) {
			return Math.round(rimasta * 100.0 / o.getMaxDamage()) + "%";
		}
		return String.valueOf(rimasta);
	}

	private static int coloreDurabilita(ItemStack o) {
		if (!o.isDamageable()) {
			return ModuloTestoHud.stile.coloreTesto.colore();
		}
		double frazione = (o.getMaxDamage() - o.getDamage()) / (double) o.getMaxDamage();
		// da verde (pieno) a rosso (quasi rotto)
		return Colori.daHsb((float) (frazione / 3.0), 0.75f, 1f);
	}

	private int larghezzaTesti(RenderBackend r, List<ItemStack> lista) {
		int max = 0;
		for (ItemStack o : lista) {
			max = Math.max(max, r.larghezzaTesto(testoDurabilita(o)));
		}
		return max;
	}

	@Override
	public int larghezza(RenderBackend r) {
		List<ItemStack> lista = oggetti(true);
		if (disposizione.is("verticale")) {
			return 4 + 16 + 3 + larghezzaTesti(r, lista) + 4;
		}
		return 4 + Math.max(1, lista.size()) * 24;
	}

	@Override
	public int altezza(RenderBackend r) {
		int n = Math.max(1, oggetti(true).size());
		return disposizione.is("verticale") ? 4 + n * RIGA : 4 + 16 + 10;
	}

	@Override
	public void disegna(RenderBackend r, boolean anteprima) {
		List<ItemStack> lista = oggetti(anteprima);
		ModuloTestoHud.disegnaSfondo(r, larghezza(r), altezza(r));
		boolean verticale = disposizione.is("verticale");
		for (int i = 0; i < lista.size(); i++) {
			ItemStack o = lista.get(i);
			int x = verticale ? 3 : 4 + i * 24 + 2;
			int y = verticale ? 3 + i * RIGA : 3;
			disegnaOggetto(o, x, y);
			String testo = testoDurabilita(o);
			if (verticale) {
				r.testo(testo, x + 19, y + 4, coloreDurabilita(o), ModuloTestoHud.stile.ombraTesto.attiva());
			} else {
				r.testo(testo, x + 8 - r.larghezzaTesto(testo) / 2.0, y + 18, coloreDurabilita(o), ModuloTestoHud.stile.ombraTesto.attiva());
			}
		}
	}

	/** Disegna l'icona di un oggetto con il renderer del gioco. */
	private static void disegnaOggetto(ItemStack o, int x, int y) {
		GlStateManager.pushMatrix();
		GlStateManager.enableRescaleNormal();
		DiffuseLighting.enable();
		MinecraftClient.getInstance().getItemRenderer().renderInGuiWithOverrides(o, x, y);
		DiffuseLighting.disable();
		GlStateManager.disableRescaleNormal();
		GlStateManager.disableLighting();
		GlStateManager.popMatrix();
	}

	@Override
	public String icona() {
		return "armatura";
	}
}
