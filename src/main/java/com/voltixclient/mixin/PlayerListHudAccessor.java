package com.voltixclient.mixin;

import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Ci permette di leggere intestazione e piè di pagina della lista Tab (sono privati). */
@Mixin(PlayerListHud.class)
public interface PlayerListHudAccessor {
	@Accessor("header")
	Text voltix$header();

	@Accessor("footer")
	Text voltix$footer();
}
