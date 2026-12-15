package com.voltixclient.moduli.hud;

import com.voltixclient.core.Testi;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.modulo.ModuloTestoHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;

import java.util.ArrayList;
import java.util.List;

/** Mostra la posizione X Y Z del giocatore e la direzione in cui guarda. */
public class CoordinateModulo extends ModuloTestoHud {
	private final ImpBooleana direzione = aggiungi(new ImpBooleana("direzione", true));
	private final ImpBooleana unaRiga = aggiungi(new ImpBooleana("una_riga", false));

	public CoordinateModulo() {
		super("coordinate", true, 0.005, 0.205);
	}

	@Override
	protected List<String[]> righe(boolean anteprima) {
		PlayerEntity p = MinecraftClient.getInstance().player;
		int x = p == null ? 128 : (int) Math.floor(p.x);
		int y = p == null ? 64 : (int) Math.floor(p.y);
		int z = p == null ? -256 : (int) Math.floor(p.z);
		List<String[]> righe = new ArrayList<>();
		if (unaRiga.attiva()) {
			righe.add(new String[]{"XYZ", x + " " + y + " " + z});
		} else {
			righe.add(new String[]{"X", String.valueOf(x)});
			righe.add(new String[]{"Y", String.valueOf(y)});
			righe.add(new String[]{"Z", String.valueOf(z)});
		}
		if (direzione.attiva()) {
			String nome = p == null ? "north" : p.getHorizontalDirection().getName();
			righe.add(new String[]{"Dir", Testi.t("voltix.direzione." + nome)});
		}
		return righe;
	}

	@Override
	public String icona() {
		return "coordinate";
	}
}
