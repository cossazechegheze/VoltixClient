package com.voltixclient.moduli.visuali;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.anim.Animazione;
import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.input.Keyboard;

/**
 * Zoom tenendo premuto C (come un cannocchiale).
 * Cambia solo il campo visivo (FOV): non cambia la prospettiva e non dà vantaggi
 * diversi da quelli già concessi da OptiFine, ammesso su Hypixel.
 */
public class ZoomModulo extends Modulo {
	private final ImpNumero livello = aggiungi(new ImpNumero("livello_zoom", 4, 2, 10, 0.5));
	private final ImpBooleana rotellina = aggiungi(new ImpBooleana("rotellina", true));
	private final ImpBooleana cameraFluida = aggiungi(new ImpBooleana("camera_fluida", true));
	private final ImpBooleana animazione = aggiungi(new ImpBooleana("animazione_zoom", true));

	/** Il fattore di zoom attuale (1 = niente zoom), animato. */
	private final Animazione fattore = new Animazione(1, 150);
	/** Lo zoom aggiunto o tolto con la rotellina durante questo zoom. */
	private double extraRotellina = 0;
	private boolean zoomando = false;
	private boolean cameraFluidaPrima = false;

	public ZoomModulo() {
		super("zoom", Categoria.VISUALI, true);
	}

	/** Chiamato a ogni frame dal GameRendererMixin: restituisce il nuovo FOV. */
	public float modificaFov(float fov) {
		MinecraftClient mc = MinecraftClient.getInstance();
		boolean tasto = attivo() && mc.currentScreen == null && VoltixClient.get().tasti.zoom > 0
			&& Keyboard.isKeyDown(VoltixClient.get().tasti.zoom);
		if (tasto != zoomando) {
			zoomando = tasto;
			extraRotellina = 0;
			// La "camera fluida" del gioco rende i movimenti più morbidi durante lo zoom.
			if (cameraFluida.attiva()) {
				if (zoomando) {
					cameraFluidaPrima = mc.options.smoothCameraEnabled;
					mc.options.smoothCameraEnabled = true;
				} else {
					mc.options.smoothCameraEnabled = cameraFluidaPrima;
				}
			}
		}
		double obiettivo = zoomando ? Math.max(1.5, Math.min(30, livello.valore() + extraRotellina)) : 1;
		if (animazione.attiva()) {
			fattore.vaiA(obiettivo);
		} else {
			fattore.imposta(obiettivo);
		}
		return (float) (fov / fattore.valore());
	}

	/** Vero mentre il tasto dello zoom è tenuto premuto. */
	public boolean zoomando() {
		return zoomando;
	}

	/** Vero se la rotellina deve cambiare lo zoom invece dell'oggetto in mano. */
	public boolean usaRotellina() {
		return zoomando && rotellina.attiva();
	}

	/** Rotellina in su = più zoom, in giù = meno zoom. */
	public void rotellina(int direzione) {
		extraRotellina += direzione > 0 ? 1 : -1;
	}

	@Override
	public String icona() {
		return "zoom";
	}
}
