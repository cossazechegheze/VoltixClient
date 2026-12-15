package com.voltixclient.moduli;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Conta i click del mouse nell'ultimo secondo (CPS = click al secondo).
 * Viene avvisato dal KeyBindingMixin a ogni click in gioco.
 * Usato dai moduli CPS e Keystrokes. Conta e basta: non clicca mai da solo!
 */
public final class ContatoreClick {
	private static final Deque<Long> sinistro = new ArrayDeque<>();
	private static final Deque<Long> destro = new ArrayDeque<>();

	private ContatoreClick() {
	}

	public static void clickSinistro() {
		sinistro.addLast(System.currentTimeMillis());
	}

	public static void clickDestro() {
		destro.addLast(System.currentTimeMillis());
	}

	private static int conta(Deque<Long> click) {
		long limite = System.currentTimeMillis() - 1000;
		while (!click.isEmpty() && click.peekFirst() < limite) {
			click.pollFirst(); // togliamo i click più vecchi di un secondo
		}
		return click.size();
	}

	public static int cpsSinistro() {
		return conta(sinistro);
	}

	public static int cpsDestro() {
		return conta(destro);
	}
}
