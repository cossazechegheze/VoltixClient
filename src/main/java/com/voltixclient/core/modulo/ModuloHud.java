package com.voltixclient.core.modulo;

import com.voltixclient.core.render.RenderBackend;

/**
 * Un modulo che disegna qualcosa sull'HUD (lo schermo di gioco).
 *
 * La posizione è salvata IN PROPORZIONE allo schermo (da 0 a 1):
 * x = 0.5 vuol dire "a metà schermo". Così l'elemento resta al posto
 * giusto anche cambiando risoluzione o scala dell'interfaccia.
 */
public abstract class ModuloHud extends Modulo {
	private double posX;
	private double posY;
	private final double posXBase;
	private final double posYBase;

	protected ModuloHud(String id, boolean attivoDiBase, double posX, double posY) {
		super(id, Categoria.HUD, attivoDiBase);
		this.posX = posX;
		this.posY = posY;
		this.posXBase = posX;
		this.posYBase = posY;
	}

	public double posX() {
		return posX;
	}

	public double posY() {
		return posY;
	}

	public void impostaPosizione(double x, double y) {
		posX = Math.max(0, Math.min(1, x));
		posY = Math.max(0, Math.min(1, y));
		com.voltixclient.sviluppo.Osservatore.evento("posizione " + id() + " " + Math.round(posX * 1000) / 1000.0 + " " + Math.round(posY * 1000) / 1000.0);
	}

	public void ripristinaPosizione() {
		posX = posXBase;
		posY = posYBase;
	}

	/** Larghezza attuale dell'elemento (in pixel dell'interfaccia). */
	public abstract int larghezza(RenderBackend r);

	/** Altezza attuale dell'elemento. */
	public abstract int altezza(RenderBackend r);

	/**
	 * Disegna l'elemento con l'angolo in alto a sinistra in (0, 0).
	 * Se anteprima è vero stiamo nell'editor dell'HUD: mostra dati di esempio
	 * quando quelli veri non ci sono (es. nessun effetto attivo).
	 */
	public abstract void disegna(RenderBackend r, boolean anteprima);

	/** Posizione in pixel, calcolata dalla proporzione e tenuta dentro lo schermo. */
	public int pixelX(RenderBackend r, int larghezzaSchermo) {
		int max = Math.max(0, larghezzaSchermo - larghezza(r));
		return (int) Math.round(Math.min(posX * larghezzaSchermo, max));
	}

	public int pixelY(RenderBackend r, int altezzaSchermo) {
		int max = Math.max(0, altezzaSchermo - altezza(r));
		return (int) Math.round(Math.min(posY * altezzaSchermo, max));
	}
}
