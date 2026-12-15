package com.voltixclient.mixin;

import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Ci permette di usare addFeature (che è "protected") per aggiungere lo strato 3D. */
@Mixin(LivingEntityRenderer.class)
public interface LivingEntityRendererAccessor {
	@Invoker("addFeature")
	boolean voltix$aggiungi(FeatureRenderer<?> feature);
}
