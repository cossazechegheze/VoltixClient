package com.voltixclient.mixin;

import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.utilita.ChatModulo;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * Chat: orario prima dei messaggi, messaggi uguali uniti con "(x2)",
 * trasparenza dello sfondo. Non scrive mai niente da sola.
 */
@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
	@Shadow
	@Final
	private List<ChatHudLine> messages;
	@Shadow
	@Final
	private List<ChatHudLine> visibleMessages;

	@Shadow
	protected abstract void addMessage(Text message, int messageId, int timestamp, boolean ignoreLimit);

	@Unique
	private String voltix$ultimo = null;
	@Unique
	private int voltix$volte = 0;
	@Unique
	private int voltix$righe = 0;

	@Redirect(method = "addMessage(Lnet/minecraft/text/Text;I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/ChatHud;addMessage(Lnet/minecraft/text/Text;IIZ)V"))
	private void voltix$nuovo(ChatHud chat, Text messaggio, int id, int tempo, boolean ignora) {
		VoltixClient v = VoltixClient.get();
		ChatModulo m = v == null ? null : v.moduli.get(ChatModulo.class);
		if (m == null || !m.attivo()) {
			voltix$ultimo = null;
			addMessage(messaggio, id, tempo, ignora);
			return;
		}
		String testo = messaggio.asFormattedString();
		Text daMostrare = messaggio;
		if (m.compatta() && id == 0 && testo.equals(voltix$ultimo) && !messages.isEmpty()
				&& voltix$righe > 0 && voltix$righe <= visibleMessages.size()) {
			// Stesso messaggio di prima: togliamo quello vecchio e scriviamo "(x2)", "(x3)"...
			for (int i = 0; i < voltix$righe; i++) {
				visibleMessages.remove(0);
			}
			messages.remove(0);
			voltix$volte++;
			daMostrare = messaggio.copy().append(new LiteralText(" §7(x" + voltix$volte + ")"));
		} else {
			voltix$volte = 1;
		}
		voltix$ultimo = testo;
		if (m.orario()) {
			daMostrare = new LiteralText(ChatModulo.testoOrario()).append(daMostrare);
		}
		int prima = visibleMessages.size();
		addMessage(daMostrare, id, tempo, ignora);
		voltix$righe = Math.max(1, visibleMessages.size() - prima);
	}

	@Redirect(method = "render(I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/ChatHud;fill(IIIII)V", ordinal = 0))
	private void voltix$sfondo(int x1, int y1, int x2, int y2, int colore) {
		VoltixClient v = VoltixClient.get();
		ChatHud.fill(x1, y1, x2, y2, v == null ? colore : v.moduli.get(ChatModulo.class).coloreSfondo(colore));
	}
}
