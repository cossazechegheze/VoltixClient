package com.voltixclient.moduli.hud;

import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.modulo.ModuloHud;
import com.voltixclient.core.modulo.ModuloTestoHud;
import com.voltixclient.core.render.RenderBackend;
import com.voltixclient.moduli.ContatoreClick;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Mostra i tasti premuti: W A S D, i click del mouse e la barra spaziatrice.
 * Legge solo se un tasto è premuto: non preme mai niente da solo.
 */
public class KeystrokesModulo extends ModuloHud {
	private static final int TASTO = 22;   // lato di un tasto in pixel
	private static final int SPAZIO = 2;   // spazio tra i tasti

	private final ImpBooleana mouse = aggiungi(new ImpBooleana("mostra_mouse", true));
	private final ImpBooleana spazio = aggiungi(new ImpBooleana("mostra_spazio", true));
	private final ImpBooleana cps = aggiungi(new ImpBooleana("mostra_cps", true));

	public KeystrokesModulo() {
		super("keystrokes", true, 0.005, 0.40);
	}

	/** Vero se il tasto di questa KeyBinding è premuto adesso (tastiera o mouse). */
	private static boolean premuto(KeyBinding tasto) {
		int codice = tasto.getCode();
		if (codice < 0) {
			return Mouse.isButtonDown(codice + 100); // i tasti del mouse sono -100, -99...
		}
		return codice > 0 && Keyboard.isKeyDown(codice);
	}

	@Override
	public int larghezza(RenderBackend r) {
		return TASTO * 3 + SPAZIO * 2;
	}

	@Override
	public int altezza(RenderBackend r) {
		int a = TASTO * 2 + SPAZIO;
		if (mouse.attiva()) {
			a += SPAZIO + TASTO;
		}
		if (spazio.attiva()) {
			a += SPAZIO + 12;
		}
		return a;
	}

	@Override
	public void disegna(RenderBackend r, boolean anteprima) {
		GameOptions o = MinecraftClient.getInstance().options;
		int l = larghezza(r);
		tasto(r, TASTO + SPAZIO, 0, TASTO, TASTO, nomeTasto(o.forwardKey), premuto(o.forwardKey));
		int y = TASTO + SPAZIO;
		tasto(r, 0, y, TASTO, TASTO, nomeTasto(o.leftKey), premuto(o.leftKey));
		tasto(r, TASTO + SPAZIO, y, TASTO, TASTO, nomeTasto(o.backKey), premuto(o.backKey));
		tasto(r, (TASTO + SPAZIO) * 2, y, TASTO, TASTO, nomeTasto(o.rightKey), premuto(o.rightKey));
		y += TASTO + SPAZIO;
		if (mouse.attiva()) {
			int metà = (l - SPAZIO) / 2;
			String sx = cps.attiva() ? ContatoreClick.cpsSinistro() + " CPS" : "LMB";
			String dx = cps.attiva() ? ContatoreClick.cpsDestro() + " CPS" : "RMB";
			tasto(r, 0, y, metà, TASTO, sx, premuto(o.attackKey));
			tasto(r, metà + SPAZIO, y, l - metà - SPAZIO, TASTO, dx, premuto(o.useKey));
			y += TASTO + SPAZIO;
		}
		if (spazio.attiva()) {
			boolean giù = premuto(o.jumpKey);
			disegnaSfondoTasto(r, 0, y, l, 12, giù);
			// una lineetta al posto della scritta "spazio"
			r.rettangolo(l / 2.0 - 12, y + 5.5, 24, 1, giù ? Colori.BLU_NOTTE : ModuloTestoHud.stile.coloreTesto.colore());
		}
	}

	private static String nomeTasto(KeyBinding tasto) {
		int codice = tasto.getCode();
		if (codice <= 0 || codice >= Keyboard.KEYBOARD_SIZE) {
			return "?";
		}
		String nome = Keyboard.getKeyName(codice);
		return nome == null ? "?" : nome;
	}

	private static void disegnaSfondoTasto(RenderBackend r, int x, int y, int l, int a, boolean giù) {
		double raggio = ModuloTestoHud.stile.arrotondamento.valore();
		if (giù) {
			r.rettangoloArrotondato(x, y, l, a, raggio, Colori.conAlfa(Colori.accento(), 0.85));
		} else {
			int fondo = Colori.conAlfa(Colori.BLU_NOTTE, ModuloTestoHud.stile.opacitaSfondo.valore() / 100.0);
			r.rettangoloArrotondato(x, y, l, a, raggio, fondo);
		}
	}

	private static void tasto(RenderBackend r, int x, int y, int l, int a, String testo, boolean giù) {
		disegnaSfondoTasto(r, x, y, l, a, giù);
		int colore = giù ? Colori.BLU_NOTTE : ModuloTestoHud.stile.coloreTesto.colore();
		int lt = r.larghezzaTesto(testo);
		r.testo(testo, x + (l - lt) / 2.0, y + (a - 8) / 2.0, colore, !giù && ModuloTestoHud.stile.ombraTesto.attiva());
	}

	@Override
	public String icona() {
		return "keystrokes";
	}
}
