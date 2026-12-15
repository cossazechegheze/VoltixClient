package com.voltixclient.core.render;

/**
 * Tutto quello che serve per disegnare l'interfaccia, senza dipendere da Minecraft.
 *
 * Il core (moduli, menu) disegna SOLO attraverso questa interfaccia.
 * Per la 1.8.9 c'è Render189; per portare VoltixClient su un'altra versione
 * basta scrivere un'altra implementazione di questa interfaccia.
 *
 * I colori sono sempre ARGB (0xAARRGGBB). Le coordinate sono in pixel
 * dell'interfaccia (quelli "scalati" dalla scala GUI).
 */
public interface RenderBackend {
	/** Rettangolo pieno. */
	void rettangolo(double x, double y, double l, double a, int colore);

	/** Rettangolo con gli angoli arrotondati. */
	void rettangoloArrotondato(double x, double y, double l, double a, double raggio, int colore);

	/** Solo il bordo di un rettangolo arrotondato. */
	void bordoArrotondato(double x, double y, double l, double a, double raggio, double spessore, int colore);

	/** Rettangolo sfumato dall'alto (colore1) al basso (colore2). */
	void gradienteVerticale(double x, double y, double l, double a, int colore1, int colore2);

	/** Rettangolo sfumato da sinistra (colore1) a destra (colore2). */
	void gradienteOrizzontale(double x, double y, double l, double a, int colore1, int colore2);

	/** Un "alone" morbido attorno a un rettangolo arrotondato (effetto luce). */
	void alone(double x, double y, double l, double a, double raggio, double ampiezza, int colore);

	/** Cerchio pieno. */
	void cerchio(double cx, double cy, double raggio, int colore);

	/** Linea tra due punti. */
	void linea(double x1, double y1, double x2, double y2, double spessore, int colore);

	/** Testo. Restituisce la larghezza disegnata. */
	int testo(String testo, double x, double y, int colore, boolean ombra);

	/** Testo ingrandito o rimpicciolito (scala 1 = normale). */
	void testoScalato(String testo, double x, double y, double scala, int colore, boolean ombra);

	int larghezzaTesto(String testo);

	int altezzaTesto();

	/** Accorcia un testo con "..." se è più largo di 'larghezza'. */
	String accorcia(String testo, int larghezza);

	/**
	 * Disegna un'immagine della mod (es. "voltixclient-logo-512.png") o del gioco.
	 * risorsa = "namespace:percorso", es. "voltixclient:voltixclient-logo-512.png"
	 */
	void immagine(String risorsa, double x, double y, double l, double a, int colore);

	/** Disegna una parte di un'immagine: (u, v, lu, av) in pixel della texture grande (tl x ta). */
	void immagineParziale(String risorsa, double x, double y, double l, double a,
	                      double u, double v, double lu, double av, double tl, double ta, int colore);

	/** Da qui in poi disegna solo dentro questo rettangolo (es. liste che scorrono). */
	void inizioRitaglio(double x, double y, double l, double a);

	void fineRitaglio();

	void salva();

	void ripristina();

	void sposta(double x, double y);

	void scala(double fattore);

	/**
	 * Quanti pixel reali dello schermo vale un'unità di coordinate.
	 * Serve al ritaglio, che lavora in pixel veri.
	 */
	void impostaPixelPerUnita(double fattore);

	/** Trasparenza di tutto quello che si disegna dopo (0 = invisibile, 1 = normale). */
	void impostaAlfaGlobale(double alfa);
}
