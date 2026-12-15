package com.voltixclient.gui;

import com.voltixclient.VoltixClient;
import com.voltixclient.core.render.RenderBackend;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.Window;
import org.lwjgl.input.Mouse;

/**
 * Base delle schermate di VoltixClient (menu ed editor dell'HUD).
 *
 * Minecraft ha la sua "scala GUI" (1x, 2x, 3x...), che rende tutto enorme sugli
 * schermi grandi. Le nostre schermate usano una scala propria: circa 1 unità
 * ogni pixel fino a 720p, 2 pixel per unità sugli schermi Full HD e oltre.
 * Così il menu ha sempre spazio e il testo resta nitido.
 *
 * Le schermate figlie scrivono solo:  disegna, cliccato, rilasciato, rotellina, tasto.
 */
public abstract class SchermataVoltix extends Screen {
	/** Pixel reali per ogni unità delle nostre coordinate. */
	protected int pixelPerUnita = 1;
	/** Larghezza e altezza dello schermo nelle nostre unità. */
	protected int larghezza;
	protected int altezza;

	protected RenderBackend r() {
		return VoltixClient.get().render;
	}

	private void aggiornaScala() {
		pixelPerUnita = Math.max(1, Math.min(4, client.height / 540));
		larghezza = client.width / pixelPerUnita;
		altezza = client.height / pixelPerUnita;
	}

	/** Posizione del mouse nelle nostre unità. */
	protected double mouseX() {
		return Mouse.getX() / (double) pixelPerUnita;
	}

	protected double mouseY() {
		return (client.height - Mouse.getY() - 1) / (double) pixelPerUnita;
	}

	@Override
	public final void render(int mouseXGioco, int mouseYGioco, float delta) {
		aggiornaScala();
		primaDelDisegno(mouseXGioco, mouseYGioco, delta);
		Window finestra = new Window(client);
		RenderBackend r = r();
		// Nuovo frame: le coordinate di Minecraft valgono 'scala GUI' pixel ciascuna.
		r.impostaPixelPerUnita(finestra.getScaleFactor());
		r.salva();
		// Passiamo dalla scala di Minecraft alla nostra.
		r.scala(pixelPerUnita / (double) finestra.getScaleFactor());
		disegna(r, mouseX(), mouseY(), delta);
		r.ripristina();
	}

	@Override
	public void handleMouse() {
		aggiornaScala();
		double mx = Mouse.getEventX() / (double) pixelPerUnita;
		double my = (client.height - Mouse.getEventY() - 1) / (double) pixelPerUnita;
		int pulsante = Mouse.getEventButton();
		if (pulsante != -1) {
			if (Mouse.getEventButtonState()) {
				cliccato(mx, my, pulsante);
			} else {
				rilasciato(mx, my, pulsante);
			}
		}
		int rotella = Mouse.getEventDWheel();
		if (rotella != 0) {
			rotellina(mx, my, rotella > 0 ? 1 : -1);
		}
	}

	@Override
	protected void keyPressed(char carattere, int codice) {
		tasto(carattere, codice);
	}

	@Override
	public boolean shouldPauseGame() {
		return false;
	}

	/** Per disegnare qualcosa con le coordinate di Minecraft prima del resto (es. lo sfondo). */
	protected void primaDelDisegno(int mouseX, int mouseY, float delta) {
	}

	protected abstract void disegna(RenderBackend r, double mx, double my, float delta);

	protected void cliccato(double mx, double my, int pulsante) {
	}

	protected void rilasciato(double mx, double my, int pulsante) {
	}

	protected void rotellina(double mx, double my, int direzione) {
	}

	protected void tasto(char carattere, int codice) {
	}
}
