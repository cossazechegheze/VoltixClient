package com.voltixclient.render;

/**
 * Le misure di corona e logo sul nametag (il nome sopra la testa), tutte in un posto:
 *
 *     [corona][2][logo][2]Nome
 *
 * x = 0 è dove inizia il testo del nome; le icone vanno a sinistra (x negativa).
 * Il testo di Minecraft è alto 8 pixel: la corona è alta 8 (come il testo), il logo 9.
 * Lo sfondo nero si allarga dello stesso spazio a destra e a sinistra, così il nome
 * resta al centro.
 */
public final class EtichettaNome {
	public static final int LATO_LOGO = 9;
	public static final int Y_LOGO = -1;
	/** La corona è 15x11 pixel: alta 8 come il testo → larga 11. */
	public static final int ALTEZZA_CORONA = 8;
	public static final int LARGHEZZA_CORONA = 11;
	public static final int Y_CORONA = 0;
	public static final int SPAZIO = 2;

	private EtichettaNome() {
	}

	/** Dove inizia il logo (sempre subito a sinistra del nome). */
	public static int xLogo() {
		return -(LATO_LOGO + SPAZIO);
	}

	/** Dove inizia la corona: a sinistra del logo, o del nome se il logo non c'è. */
	public static int xCorona(boolean conLogo) {
		return (conLogo ? xLogo() : 0) - (LARGHEZZA_CORONA + SPAZIO);
	}

	/** Quanto allargare lo sfondo (in totale: metà a sinistra e metà a destra). */
	public static int larghezzaInPiu(boolean corona, boolean logo) {
		int sinistra = 0;
		if (logo) {
			sinistra += LATO_LOGO + SPAZIO;
		}
		if (corona) {
			sinistra += LARGHEZZA_CORONA + SPAZIO;
		}
		return sinistra * 2;
	}
}
