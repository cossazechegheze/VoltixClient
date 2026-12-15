package com.voltixclient.gui.componenti;

/** Un rettangolo sullo schermo: serve per sapere se il mouse è sopra qualcosa. */
public final class Area {
	public final double x;
	public final double y;
	public final double l;
	public final double a;

	public Area(double x, double y, double l, double a) {
		this.x = x;
		this.y = y;
		this.l = l;
		this.a = a;
	}

	public boolean contiene(double mx, double my) {
		return mx >= x && mx < x + l && my >= y && my < y + a;
	}

	public static boolean dentro(double mx, double my, double x, double y, double l, double a) {
		return mx >= x && mx < x + l && my >= y && my < y + a;
	}
}
