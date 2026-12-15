package com.voltixclient.render;

import com.voltixclient.VoltixClient;
import com.voltixclient.moduli.visuali.Skin3DModulo;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;

/** Lo "strato" che il gioco disegna insieme al giocatore: chiama Skin3DModulo. */
public class StratoSkin3D implements FeatureRenderer<AbstractClientPlayerEntity> {
	private final PlayerEntityRenderer renderer;

	public StratoSkin3D(PlayerEntityRenderer renderer) {
		this.renderer = renderer;
	}

	@Override
	public void render(AbstractClientPlayerEntity giocatore, float a, float b, float tickDelta, float eta, float yaw, float pitch, float scala) {
		VoltixClient v = VoltixClient.get();
		if (v == null || giocatore.isInvisible()) {
			return;
		}
		Skin3DModulo m = v.moduli.get(Skin3DModulo.class);
		if (m.usaPer(giocatore)) {
			m.disegna(giocatore, renderer.getModel(), scala);
		}
	}

	@Override
	public boolean combineTextures() {
		return true; // così diventa rosso anche lui quando il giocatore viene colpito
	}
}
