package com.voltixclient.moduli.visuali;

import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;

/**
 * Nametags: i nomi sopra la testa dei giocatori.
 *  - nascondi gli altri: non disegna i nomi degli altri giocatori;
 *  - il mio nome in terza persona: in F5 e in Freelook vedi anche il tuo nome;
 *  - logo Voltix: il fulmine accanto al nome di chi usa VoltixClient
 *    (sopra la testa e nella lista Tab). Lo vede solo chi usa VoltixClient.
 */
public class NametagModulo extends Modulo {
	private final ImpBooleana mostraAltri = aggiungi(new ImpBooleana("mostra_altri", true));
	private final ImpBooleana mioInTerzaPersona = aggiungi(new ImpBooleana("mio_terza_persona", true));
	private final ImpBooleana logo = aggiungi(new ImpBooleana("logo_voltix", true));
	private final ImpBooleana logoTab = aggiungi(new ImpBooleana("logo_tab", true));

	public NametagModulo() {
		super("nametag", Categoria.VISUALI, true);
	}

	public boolean mostraAltri() {
		return !attivo() || mostraAltri.attiva();
	}

	public boolean mioInTerzaPersona() {
		return attivo() && mioInTerzaPersona.attiva();
	}

	public boolean logo() {
		return attivo() && logo.attiva();
	}

	public boolean logoTab() {
		return attivo() && logoTab.attiva();
	}

	@Override
	public String icona() {
		return "nametag";
	}
}
