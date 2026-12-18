package com.voltixclient.mixin;

import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.visuali.ZoomModulo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerInventory;
import org.lwjgl.input.Keyboard;
import com.voltixclient.gui.VoltixMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin su MinecraftClient, il "cuore" del gioco.
 * Un mixin aggiunge il nostro codice dentro un metodo di Minecraft.
 */
@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {
	/** All'inizio di ogni tick (20 volte al secondo) avvisiamo VoltixClient. */
	@Inject(method = "tick()V", at = @At("HEAD"))
	private void voltix$tick(CallbackInfo ci) {
		VoltixClient.onTick();
	}

	@org.spongepowered.asm.mixin.Unique
	private String voltix$ultimoEvento = "";

	/**
	 * handleKeyInput viene chiamato per ogni tasto premuto o rilasciato,
	 * sia in gioco sia con un menu aperto: qui leggiamo i tasti di VoltixClient.
	 */
	@Inject(method = "handleKeyInput()V", at = @At("HEAD"))
	private void voltix$tasto(CallbackInfo ci) {
		// Se un tasto apre un menu, Minecraft chiama handleKeyInput una seconda volta per lo
		// stesso tasto (dal menu appena aperto): lo contiamo una volta sola.
		String evento = com.voltixclient.core.tasti.EventoTasto.impronta();
		if (evento.equals(voltix$ultimoEvento)) {
			return;
		}
		voltix$ultimoEvento = evento;
		if (VoltixClient.get() != null && Keyboard.getEventKeyState() && !Keyboard.isRepeatEvent()) {
			int tasto = Keyboard.getEventKey() == 0 ? Keyboard.getEventCharacter() + 256 : Keyboard.getEventKey();
			// ATTENZIONE: i caratteri senza tasto (es. lettere accentate o scritte con Alt) arrivano come
			// carattere + 256, fuori dall'elenco dei nomi di LWJGL: getKeyName(303) fa chiudere il gioco.
			// Per questo il nome lo chiediamo solo se il codice è valido (e solo nelle prove).
			if (com.voltixclient.sviluppo.Osservatore.ATTIVO) {
				String nome = tasto > 0 && tasto < Keyboard.KEYBOARD_SIZE ? Keyboard.getKeyName(tasto) : "carattere";
				com.voltixclient.sviluppo.Osservatore.evento("tasto " + tasto + " (" + nome + ")");
			}
			VoltixClient.get().tastoPremuto(tasto);
		}
	}

	/**
	 * Mentre si fa lo zoom, la rotellina del mouse cambia lo zoom invece di
	 * cambiare l'oggetto selezionato nella barra.
	 */
	@Redirect(method = "tick()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerInventory;scrollInHotbar(I)V"))
	private void voltix$rotellina(PlayerInventory inventario, int direzione) {
		ZoomModulo zoom = VoltixClient.get() == null ? null : VoltixClient.get().moduli.get(ZoomModulo.class);
		if (zoom != null && zoom.usaRotellina()) {
			zoom.rotellina(direzione);
		} else {
			inventario.scrollInHotbar(direzione);
		}
	}

	/** Prima che il gioco si chiuda salviamo la configurazione. */
	@Inject(method = "stop()V", at = @At("HEAD"))
	private void voltix$chiusura(CallbackInfo ci) {
		if (VoltixClient.get() != null) {
			VoltixClient.get().allaChiusura();
		}
	}

	/**
	 * Quando il gioco vuole aprire il menu principale di Minecraft, apriamo
	 * il nostro (se nelle opzioni c'è "Menu Voltix"). Il gioco apre il menu
	 * principale sia con new TitleScreen() sia con "nessuna schermata e nessun mondo".
	 */
	@Inject(method = "setScreen(Lnet/minecraft/client/gui/screen/Screen;)V", at = @At("HEAD"), cancellable = true)
	private void voltix$menuPrincipale(Screen schermata, CallbackInfo ci) {
		VoltixClient v = VoltixClient.get();
		MinecraftClient mc = (MinecraftClient) (Object) this;
		if (v == null || !v.opzioni.menuPrincipale.menuVoltix.attiva()) {
			return;
		}
		boolean menu = schermata != null && schermata.getClass() == TitleScreen.class;
		boolean vuoto = schermata == null && mc.world == null;
		if (menu || vuoto) {
			ci.cancel();
			mc.setScreen(new VoltixMenuScreen());
		}
	}
}
