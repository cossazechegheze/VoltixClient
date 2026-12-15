package com.voltixclient.core.modulo;

import com.voltixclient.core.Testi;
import com.voltixclient.core.impostazioni.GruppoImpostazioni;

/**
 * Un modulo di VoltixClient (es. FPS, Zoom, Fullbright).
 *
 * Ogni modulo ha un nome, una descrizione, una categoria, può essere
 * acceso o spento, messo tra i preferiti e ha le sue impostazioni.
 * Per creare un nuovo modulo: estendi questa classe e registralo in
 * VoltixClient (vedi IDEE_FUTURE.md).
 */
public abstract class Modulo extends GruppoImpostazioni {
	private final Categoria categoria;
	private final boolean attivoDiBase;
	private boolean attivo;
	private boolean preferito;
	/**
	 * Vero quando il server in cui siamo non permette questo modulo
	 * (vedi core/regole/GestoreRegole). Il modulo resta "acceso" nella
	 * configurazione, ma non funziona finché non usciamo dal server.
	 */
	private boolean bloccato;

	protected Modulo(String id, Categoria categoria, boolean attivoDiBase) {
		super(id);
		this.categoria = categoria;
		this.attivoDiBase = attivoDiBase;
		this.attivo = attivoDiBase;
	}

	public String nome() {
		return Testi.t("voltix.modulo." + id());
	}

	public String descrizione() {
		return Testi.t("voltix.modulo." + id() + ".desc");
	}

	public Categoria categoria() {
		return categoria;
	}

	/** Vero se il modulo sta funzionando adesso (acceso e non bloccato dal server). */
	public boolean attivo() {
		return attivo && !bloccato;
	}

	/** Lo stato scelto dal giocatore, quello che salviamo nella configurazione. */
	public boolean attivoScelto() {
		return attivo;
	}

	public void impostaAttivo(boolean nuovo) {
		if (nuovo == attivo) {
			return;
		}
		boolean prima = attivo();
		attivo = nuovo;
		avvisaCambio(prima);
	}

	/** Accende o spegne. Se il modulo è bloccato dal server non fa niente. */
	public void inverti() {
		if (!bloccato) {
			impostaAttivo(!attivo);
		}
	}

	public boolean bloccato() {
		return bloccato;
	}

	/** Chiamato dalle regole dei server quando entriamo o usciamo da un server. */
	public void impostaBloccato(boolean nuovo) {
		if (nuovo == bloccato) {
			return;
		}
		boolean prima = attivo();
		bloccato = nuovo;
		avvisaCambio(prima);
	}

	/** Se il modulo è passato da acceso a spento (o il contrario) lo avvisiamo. */
	private void avvisaCambio(boolean prima) {
		boolean dopo = attivo();
		if (dopo && !prima) {
			allAttivazione();
		} else if (!dopo && prima) {
			allaDisattivazione();
		}
	}

	public boolean preferito() {
		return preferito;
	}

	public void impostaPreferito(boolean nuovo) {
		preferito = nuovo;
	}

	public boolean attivoDiBase() {
		return attivoDiBase;
	}

	/** Chiamato quando il modulo viene acceso (i moduli possono sovrascriverlo). */
	protected void allAttivazione() {
	}

	/** Chiamato quando il modulo viene spento. */
	protected void allaDisattivazione() {
	}

	/** Chiamato a ogni tick del gioco, solo se il modulo è attivo. */
	public void tick() {
	}

	/**
	 * L'icona disegnata sulla card: un nome tra quelli di IconeModuli
	 * (disegni fatti di semplici linee).
	 */
	public abstract String icona();
}
