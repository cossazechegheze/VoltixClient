package com.voltixclient.mixin;

import com.voltixclient.moduli.ContatoreClick;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Conta i click per i moduli CPS e Keystrokes.
 * Il gioco chiama onKeyPressed quando premi un tasto in gioco; per il mouse
 * usa codici negativi: -100 = sinistro, -99 = destro. Noi contiamo soltanto.
 */
@Mixin(KeyBinding.class)
public class KeyBindingMixin {
	@Inject(method = "onKeyPressed(I)V", at = @At("HEAD"))
	private static void voltix$click(int codice, CallbackInfo ci) {
		if (codice == -100) {
			ContatoreClick.clickSinistro();
		} else if (codice == -99) {
			ContatoreClick.clickDestro();
		}
	}
}
