package com.voltixclient.core.impostazioni;

import com.google.gson.JsonElement;
import com.voltixclient.core.Testi;

/**
 * Una singola impostazione di un modulo (es. "Colore", "Livello zoom").
 *
 * @param <T> il tipo del valore: Boolean, Double, String o Integer (colore)
 */
public abstract class Impostazione<T> {
	/** Chiave usata nel file di configurazione e per le traduzioni. */
	private final String id;
	private final T predefinito;
	protected T valore;

	protected Impostazione(String id, T predefinito) {
		this.id = id;
		this.predefinito = predefinito;
		this.valore = predefinito;
	}

	public String id() {
		return id;
	}

	/** Il nome tradotto, letto dal file .lang (chiave voltix.imp.<id>). */
	public String nome() {
		return Testi.t("voltix.imp." + id);
	}

	public T valore() {
		return valore;
	}

	/** Se falso, la riga non compare nel menu (es. "Mostra la mia corona" per chi non è developer). */
	public boolean visibile() {
		return true;
	}

	public void imposta(T nuovo) {
		if (com.voltixclient.sviluppo.Osservatore.ATTIVO && nuovo != null && !nuovo.equals(valore)) {
			com.voltixclient.sviluppo.Osservatore.evento("imp " + id() + " = " + nuovo);
		}
		this.valore = nuovo;
	}

	public void ripristina() {
		this.valore = predefinito;
	}

	/** Trasforma il valore in JSON per salvarlo. */
	public abstract JsonElement salva();

	/** Legge il valore dal JSON. Se il dato è rovinato tiene quello attuale. */
	public abstract void carica(JsonElement json);
}
