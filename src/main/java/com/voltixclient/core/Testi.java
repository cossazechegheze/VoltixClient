package com.voltixclient.core;

/**
 * Le scritte del client, tradotte nella lingua del gioco.
 *
 * Il "core" non conosce Minecraft, quindi non sa come tradurre: all'avvio
 * VoltixClient gli passa un "traduttore" che usa i file .lang del gioco
 * (assets/voltixclient/lang/it_IT.lang e en_US.lang).
 */
public final class Testi {
	/** Una funzione che riceve una chiave (es. "voltix.menu.cerca") e restituisce il testo. */
	public interface Traduttore {
		String traduci(String chiave, Object... argomenti);
	}

	private static Traduttore traduttore = (chiave, argomenti) -> chiave;

	private Testi() {
	}

	public static void impostaTraduttore(Traduttore nuovo) {
		traduttore = nuovo;
	}

	/** Traduce una chiave. Esempio: Testi.t("voltix.menu.cerca") -> "Cerca..." */
	public static String t(String chiave, Object... argomenti) {
		return traduttore.traduci(chiave, argomenti);
	}
}
