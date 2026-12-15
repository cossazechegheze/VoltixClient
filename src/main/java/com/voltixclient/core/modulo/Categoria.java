package com.voltixclient.core.modulo;

import com.voltixclient.core.Testi;

/** Le categorie dei moduli (le schede in alto nella pagina Mod). */
public enum Categoria {
	HUD("hud"),
	VISUALI("visuali"),
	UTILITA("utilita");

	private final String id;

	Categoria(String id) {
		this.id = id;
	}

	public String nome() {
		return Testi.t("voltix.categoria." + id);
	}
}
