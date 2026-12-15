package com.voltixclient.moduli.utilita;

import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;

import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Chat: personalizza come si vede la chat.
 *  - orario prima di ogni messaggio ([14:05]);
 *  - opacità dello sfondo;
 *  - messaggi uguali di fila uniti in uno solo con "(x3)".
 * Solo aspetto: non scrive e non risponde mai da sola.
 */
public class ChatModulo extends Modulo {
	private final ImpBooleana orario = aggiungi(new ImpBooleana("orario", true));
	private final ImpNumero opacita = aggiungi(new ImpNumero("opacita_chat", 50, 0, 100, 5));
	private final ImpBooleana compatta = aggiungi(new ImpBooleana("compatta", true));

	public ChatModulo() {
		super("chat", Categoria.UTILITA, false);
	}

	public boolean orario() {
		return attivo() && orario.attiva();
	}

	public boolean compatta() {
		return attivo() && compatta.attiva();
	}

	/** "[14:05] " in grigio. */
	public static String testoOrario() {
		return "§7[" + new SimpleDateFormat("HH:mm").format(new Date()) + "] §r";
	}

	/** Lo sfondo della chat: il gioco usa nero con trasparenza; noi cambiamo solo la trasparenza. */
	public int coloreSfondo(int originale) {
		if (!attivo()) {
			return originale;
		}
		int alfaOriginale = originale >>> 24 & 0xFF;
		// il gioco usa alfa = 128 al massimo (metà): lo scaliamo con la nostra opacità
		int alfa = (int) Math.round(alfaOriginale * (opacita.valore() / 50.0));
		alfa = Math.max(0, Math.min(255, alfa));
		return alfa << 24 | (originale & 0xFFFFFF);
	}

	@Override
	public String icona() {
		return "chat";
	}
}
