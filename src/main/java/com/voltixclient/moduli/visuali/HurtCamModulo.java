package com.voltixclient.moduli.visuali;

import com.voltixclient.core.colore.Colori;
import com.voltixclient.core.impostazioni.ImpAnteprima;
import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;
import com.voltixclient.core.render.RenderBackend;

/**
 * Hurt Cam: quando vieni colpito, Minecraft inclina la visuale di lato (fino a 14 gradi).
 * Qui scegli quanto: 0% = la visuale non si inclina, 100% = come Minecraft normale.
 * Mod spenta = Minecraft normale.
 *
 * È solo un effetto della telecamera: non cambia i colpi né il movimento.
 * Le regole di Hypixel non la citano tra le modifiche ammesse, quindi su Hypixel
 * è bloccata (torna normale): vedi regole.json.
 */
public class HurtCamModulo extends Modulo {
	private final ImpNumero intensita = aggiungi(new ImpNumero("intensita", 50, 0, 100, 5));
	private final ImpAnteprima anteprima = aggiungi(new Anteprima());

	public HurtCamModulo() {
		super("hurt_cam", Categoria.VISUALI, false);
	}

	/** Per quanto moltiplicare l'inclinazione di Minecraft (1 = normale). */
	public float fattore() {
		return attivo() ? (float) (intensita.valore() / 100.0) : 1f;
	}

	/** Inclinazione di Minecraft (gradi) per un colpo al momento t (0 = appena colpito, 1 = finito). */
	public static double inclinazione(double t) {
		double f = 1 - t; // Minecraft conta all'indietro: hurtTime va da 10 a 0
		return Math.sin(f * f * f * f * Math.PI) * 14;
	}

	@Override
	public String icona() {
		return "colpo";
	}

	/** Un piccolo "schermo" con orizzonte e mirino che si inclina come nel gioco, ogni 1,5 secondi. */
	private final class Anteprima extends ImpAnteprima {
		Anteprima() {
			super("anteprima_hurt_cam");
		}

		@Override
		public double altezza() {
			return 64;
		}

		@Override
		public void disegna(RenderBackend r, double x, double y, double l) {
			double a = 56;
			double w = Math.min(l, 120);
			double sx = x + (l - w) / 2;
			r.rettangoloArrotondato(sx, y + 2, w, a, 6, 0xFF0E1626);
			double ciclo = (System.currentTimeMillis() % 1500) / 500.0; // un colpo dura mezzo secondo, poi pausa
			double t = Math.min(1, ciclo);
			double gradi = ciclo < 1 ? inclinazione(t) * intensita.valore() / 100.0 : 0;
			r.inizioRitaglio(sx, y + 2, w, a);
			r.salva();
			r.sposta(sx + w / 2, y + 2 + a / 2);
			ruota(r, -gradi);
			r.rettangolo(-w, 0, w * 2, a, 0xFF3D5A2E);          // prato
			r.rettangolo(-w, -a, w * 2, a, 0xFF5B8FD6);         // cielo
			r.rettangolo(-w, -0.5, w * 2, 1, 0x60FFFFFF);       // orizzonte
			r.ripristina();
			r.fineRitaglio();
			r.rettangolo(sx + w / 2 - 3, y + 2 + a / 2 - 0.5, 6, 1, Colori.BIANCO); // mirino (non si inclina)
			r.rettangolo(sx + w / 2 - 0.5, y + 2 + a / 2 - 3, 1, 6, Colori.BIANCO);
			r.bordoArrotondato(sx, y + 2, w, a, 6, 1, Colori.conAlfa(Colori.accento(), 0.3));
			String testo = Math.round(intensita.valore()) + "%";
			r.testo(testo, sx + w - r.larghezzaTesto(testo) - 5, y + a - 8, Colori.BIANCO, true);
		}

		private void ruota(RenderBackend r, double gradi) {
			// RenderBackend non ha "ruota": usiamo GL direttamente (siamo nel thread del disegno).
			com.mojang.blaze3d.platform.GlStateManager.rotate((float) gradi, 0, 0, 1);
		}
	}
}
