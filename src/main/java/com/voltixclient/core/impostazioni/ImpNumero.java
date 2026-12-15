package com.voltixclient.core.impostazioni;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** Un numero tra un minimo e un massimo, regolato con uno slider. */
public class ImpNumero extends Impostazione<Double> {
	private final double min;
	private final double max;
	/** Di quanto si muove lo slider a ogni scatto (es. 1 = solo numeri interi). */
	private final double passo;

	public ImpNumero(String id, double predefinito, double min, double max, double passo) {
		super(id, predefinito);
		this.min = min;
		this.max = max;
		this.passo = passo;
	}

	public double min() {
		return min;
	}

	public double max() {
		return max;
	}

	public double passo() {
		return passo;
	}

	public int intero() {
		return (int) Math.round(valore);
	}

	@Override
	public void imposta(Double nuovo) {
		double v = Math.round(nuovo / passo) * passo; // arrotonda al passo
		super.imposta(Math.max(min, Math.min(max, v)));
	}

	/** Imposta il valore da una percentuale 0..1 (posizione dello slider). */
	public void impostaPercentuale(double p) {
		imposta(min + (max - min) * p);
	}

	public double percentuale() {
		return (valore - min) / (max - min);
	}

	/** Il valore come testo: senza decimali se il passo è intero. */
	public String testo() {
		return passo >= 1 ? String.valueOf(intero()) : String.format(java.util.Locale.ROOT, "%.1f", valore);
	}

	@Override
	public JsonElement salva() {
		return new JsonPrimitive(valore);
	}

	@Override
	public void carica(JsonElement json) {
		if (json != null && json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()) {
			imposta(json.getAsDouble());
		}
	}
}
