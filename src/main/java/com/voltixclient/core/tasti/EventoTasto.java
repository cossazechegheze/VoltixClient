package com.voltixclient.core.tasti;

import org.lwjgl.input.Keyboard;

/**
 * L'"impronta" dell'evento di tastiera che il gioco sta leggendo adesso.
 *
 * Minecraft 1.8.9 consegna lo stesso evento due volte nello stesso istante (prima al gioco, poi
 * alla schermata appena aperta). Per riconoscerlo non basta l'ora dell'evento: Windows la fa
 * avanzare a scatti di circa 16 millisecondi, quindi due tasti DIVERSI premuti quasi insieme
 * hanno la stessa ora. Per questo confrontiamo ora + tasto + carattere + premuto/lasciato.
 */
public final class EventoTasto {
	private EventoTasto() {
	}

	/** L'impronta dell'evento corrente (stessa impronta = stesso evento consegnato di nuovo). */
	public static String impronta() {
		return Keyboard.getEventNanoseconds() + ":" + Keyboard.getEventKey() + ":"
			+ (int) Keyboard.getEventCharacter() + ":" + (Keyboard.getEventKeyState() ? 1 : 0);
	}
}
