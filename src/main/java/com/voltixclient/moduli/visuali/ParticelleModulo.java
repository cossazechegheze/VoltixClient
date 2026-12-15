package com.voltixclient.moduli.visuali;

import com.voltixclient.core.impostazioni.ImpBooleana;
import com.voltixclient.core.impostazioni.ImpNumero;
import com.voltixclient.core.modulo.Categoria;
import com.voltixclient.core.modulo.Modulo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.ParticleType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

/**
 * Particle Changer: quando colpisci qualcuno aggiunge particelle "critico"
 * e "incantesimo" in più, solo per estetica.
 * Le particelle le crea solo il tuo gioco: gli altri non le vedono.
 */
public class ParticelleModulo extends Modulo {
	private final ImpNumero moltiplicatore = aggiungi(new ImpNumero("moltiplicatore", 2, 1, 5, 1));
	private final ImpBooleana sempreIncantesimo = aggiungi(new ImpBooleana("sempre_incantesimo", true));
	private final ImpBooleana sempreCritico = aggiungi(new ImpBooleana("sempre_critico", false));

	public ParticelleModulo() {
		super("particelle", Categoria.VISUALI, false);
	}

	/** Chiamato dal mixin quando attacchi un'entità. */
	public void attacco(Entity colpito) {
		if (!(colpito instanceof LivingEntity)) {
			return;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		int volte = moltiplicatore.intero() - 1;
		for (int i = 0; i < volte + (sempreIncantesimo.attiva() ? 1 : 0); i++) {
			mc.particleManager.addEmitter(colpito, ParticleType.CRIT_MAGIC);
		}
		if (sempreCritico.attiva()) {
			for (int i = 0; i < Math.max(1, volte); i++) {
				mc.particleManager.addEmitter(colpito, ParticleType.CRIT);
			}
		}
	}

	@Override
	public String icona() {
		return "particelle";
	}
}
