package com.voltixclient.core.modulo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Tiene l'elenco di tutti i moduli registrati. */
public class GestoreModuli {
	private final List<Modulo> moduli = new ArrayList<>();

	public void registra(Modulo modulo) {
		moduli.add(modulo);
	}

	public List<Modulo> tutti() {
		return Collections.unmodifiableList(moduli);
	}

	public List<ModuloHud> hud() {
		List<ModuloHud> lista = new ArrayList<>();
		for (Modulo m : moduli) {
			if (m instanceof ModuloHud) {
				lista.add((ModuloHud) m);
			}
		}
		return lista;
	}

	/** Cerca un modulo per id (es. "zoom"). */
	public Modulo trova(String id) {
		for (Modulo m : moduli) {
			if (m.id().equals(id)) {
				return m;
			}
		}
		return null;
	}

	/** Cerca un modulo per classe: get(ZoomModulo.class). */
	public <M extends Modulo> M get(Class<M> classe) {
		for (Modulo m : moduli) {
			if (classe.isInstance(m)) {
				return classe.cast(m);
			}
		}
		throw new IllegalArgumentException("Modulo non registrato: " + classe.getSimpleName());
	}

	public void tick() {
		for (Modulo m : moduli) {
			if (m.attivo()) {
				m.tick();
			}
		}
	}
}
