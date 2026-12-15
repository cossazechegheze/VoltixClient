package com.voltixclient.moduli.visuali;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.input.Keyboard;

/**
 * Freelook: tenendo premuto il tasto (Alt sinistro) la telecamera gira
 * attorno al giocatore, ma il giocatore continua a guardare dritto.
 *
 * ATTENZIONE: su alcuni server (es. Hypixel) è VIETATO. Le regole dei server
 * (core/regole) lo spengono da sole appena entri in uno di quei server.
 *
 * Come funziona: quando è attivo, i movimenti del mouse cambiano i NOSTRI
 * angoli (yaw/pitch della telecamera) invece di quelli del giocatore; i mixin
 * fanno usare questi angoli alla telecamera.
 */
public class FreelookModulo extends Modulo {
	private final ImpBooleana inverti = aggiungi(new ImpBooleana("inverti_y", false));
	private final ImpBooleana tieniPremuto = aggiungi(new ImpBooleana("tieni_premuto", true));

	/** Solo per la prova automatica: fa finta che il tasto sia premuto. */
	public static boolean provaTasto = false;
	private boolean usando = false;
	private boolean tastoPrima = false;
	private int prospettivaPrima = 0;
	private float yaw;
	private float pitch;

	public FreelookModulo() {
		super("freelook", Categoria.VISUALI, false);
	}

	/** Vero mentre la telecamera è "staccata" dal giocatore. */
	public boolean usando() {
		return usando && attivo();
	}

	public float yaw() {
		return yaw;
	}

	public float pitch() {
		return pitch;
	}

	@Override
	public void tick() {
		MinecraftClient mc = MinecraftClient.getInstance();
		int codice = VoltixClient.get().tasti.freelook;
		boolean tasto = mc.currentScreen == null && mc.player != null && (provaTasto || codice > 0 && Keyboard.isKeyDown(codice));
		boolean vuole;
		if (tieniPremuto.attiva()) {
			vuole = tasto;
		} else {
			vuole = tasto && !tastoPrima ? !usando : usando; // premi una volta per accendere, una per spegnere
		}
		tastoPrima = tasto;
		if (mc.player == null) {
			vuole = false;
		}
		if (vuole && !usando) {
			inizia(mc);
		} else if (!vuole && usando) {
			ferma(mc);
		}
	}

	private void inizia(MinecraftClient mc) {
		usando = true;
		yaw = mc.player.yaw;
		pitch = mc.player.pitch;
		prospettivaPrima = mc.options.perspective;
		mc.options.perspective = 1; // terza persona, così ci vediamo
	}

	private void ferma(MinecraftClient mc) {
		usando = false;
		mc.options.perspective = prospettivaPrima;
	}

	/** Il mouse si è mosso: giriamo la telecamera (stessa formula del gioco). */
	public void muoviMouse(float dx, float dy) {
		yaw += dx * 0.15f;
		pitch += (inverti.attiva() ? dy : -dy) * 0.15f;
		pitch = Math.max(-90f, Math.min(90f, pitch));
	}

	@Override
	protected void allaDisattivazione() {
		if (usando) {
			ferma(MinecraftClient.getInstance());
		}
	}

	@Override
	public String icona() {
		return "occhio";
	}
}
