package com.voltixclient.core.mirino;

import com.voltixclient.core.mirino.DisegnoMirino.Specchio;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Prove del disegno del mirino (si lanciano con: gradlew test). */
public class DisegnoMirinoTest {
	private static final int ROSSO = 0xFFFF0000;

	@Test
	public void ilCodiceTornaUguale() {
		DisegnoMirino d = DisegnoMirino.predefinito();
		d.set(0, 0, 0x80123456);
		DisegnoMirino letto = DisegnoMirino.daCodice(d.codice());
		assertNotNull(letto);
		assertEquals(d, letto);
		assertTrue(d.codice().startsWith("VOLTIX-MIRINO-1:"));
		assertTrue("il codice deve essere corto da condividere", d.codice().length() < 200);
	}

	@Test
	public void codiciSbagliatiVengonoRifiutati() {
		assertNull(DisegnoMirino.daCodice(null));
		assertNull(DisegnoMirino.daCodice("ciao"));
		assertNull(DisegnoMirino.daCodice("VOLTIX-MIRINO-1:!!!"));
		assertNull(DisegnoMirino.daCodice("VOLTIX-MIRINO-1:AAAA"));
		String buono = DisegnoMirino.predefinito().codice();
		assertNull(DisegnoMirino.daCodice(buono.substring(0, buono.length() - 6)));
		assertNotNull(DisegnoMirino.daCodice("  " + buono + "\n"));
	}

	@Test
	public void lineaOrizzontale() {
		DisegnoMirino d = new DisegnoMirino();
		d.linea(2, 7, 6, 7, ROSSO, Specchio.NESSUNO);
		assertEquals("2,7 3,7 4,7 5,7 6,7", d.elencoPieni());
	}

	@Test
	public void lineaDiagonaleSenzaBuchi() {
		DisegnoMirino d = new DisegnoMirino();
		d.linea(0, 0, 4, 4, ROSSO, Specchio.NESSUNO);
		assertEquals("0,0 1,1 2,2 3,3 4,4", d.elencoPieni());
	}

	@Test
	public void cerchioRaggio2() {
		DisegnoMirino d = new DisegnoMirino();
		d.cerchio(7, 7, 9, 7, ROSSO, Specchio.NESSUNO);
		// I quattro punti cardinali ci sono, il centro è vuoto
		assertTrue(d.get(9, 7) != 0 && d.get(5, 7) != 0 && d.get(7, 9) != 0 && d.get(7, 5) != 0);
		assertEquals(0, d.get(7, 7));
	}

	@Test
	public void specchioQuadranti() {
		DisegnoMirino d = new DisegnoMirino();
		d.dipingi(1, 2, ROSSO, Specchio.QUADRANTI);
		assertEquals("1,2 13,2 1,12 13,12", d.elencoPieni());
	}

	@Test
	public void specchioOrizzontaleEVerticale() {
		DisegnoMirino o = new DisegnoMirino();
		o.dipingi(1, 2, ROSSO, Specchio.ORIZZONTALE);
		assertEquals("1,2 13,2", o.elencoPieni());
		DisegnoMirino v = new DisegnoMirino();
		v.dipingi(1, 2, ROSSO, Specchio.VERTICALE);
		assertEquals("1,2 1,12", v.elencoPieni());
	}

	@Test
	public void fuoriDallaGrigliaNonSuccedeNiente() {
		DisegnoMirino d = new DisegnoMirino();
		d.set(-1, 3, ROSSO);
		d.set(15, 3, ROSSO);
		assertTrue(d.vuoto());
		d.cerchio(0, 0, 14, 14, ROSSO, Specchio.NESSUNO); // cerchio enorme: solo i pezzi dentro
		assertFalse(d.vuoto());
	}

	@Test
	public void ilPredefinitoHaIlCentroPieno() {
		assertTrue(DisegnoMirino.predefinito().get(DisegnoMirino.CENTRO, DisegnoMirino.CENTRO) != 0);
	}
}
