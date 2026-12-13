package net.gitsaibot.af.util;

/**
 * Moon phase computed on the device (no download): elongation of the Moon from the Sun,
 * with the main terms of the low precision formulas of J. Meeus, "Astronomical Algorithms".
 * Accurate to about half a degree, i.e. about an hour on the phase times.
 */
public final class AfMoon {

	/** Number of phases shown: new, waxing crescent, first quarter, waxing gibbous, full, waning gibbous, last quarter, waning crescent. */
	public static final int NUM_PHASES = 8;

	private AfMoon() { }

	/** Phase angle in degrees, 0 = new moon, 90 = first quarter, 180 = full moon, 270 = last quarter. */
	public static double phaseAngle(long utcMillis) {
		double jd = utcMillis / 86400000.0 + 2440587.5;
		double t = (jd - 2451545.0) / 36525.0;

		// Sun
		double l0 = 280.46646 + 36000.76983 * t;
		double m = 357.52911 + 35999.05029 * t;
		double c = (1.914602 - 0.004817 * t) * sin(m) + 0.019993 * sin(2 * m) + 0.000289 * sin(3 * m);
		double sunLongitude = l0 + c;

		// Moon
		double lp = 218.3164477 + 481267.88123421 * t;
		double d = 297.8501921 + 445267.1114034 * t;
		double mp = 134.9633964 + 477198.8675055 * t;
		double f = 93.2720950 + 483202.0175233 * t;
		double moonLongitude = lp
				+ 6.288774 * sin(mp)
				+ 1.274027 * sin(2 * d - mp)
				+ 0.658314 * sin(2 * d)
				+ 0.213618 * sin(2 * mp)
				- 0.185116 * sin(m)
				- 0.114332 * sin(2 * f)
				+ 0.058793 * sin(2 * d - 2 * mp)
				+ 0.057066 * sin(2 * d - m - mp)
				+ 0.053322 * sin(2 * d + mp)
				+ 0.045758 * sin(2 * d - m)
				- 0.040923 * sin(m - mp)
				- 0.034720 * sin(d)
				- 0.030383 * sin(m + mp);

		return normalize(moonLongitude - sunLongitude);
	}

	/** Phase index 0..7 (0 = new moon), each phase covering 45 degrees centred on its angle. */
	public static int phaseIndex(double angle) {
		return (int) Math.floor(normalize(angle + 22.5) / 45.0) % NUM_PHASES;
	}

	public static int phaseIndex(long utcMillis) {
		return phaseIndex(phaseAngle(utcMillis));
	}

	static double normalize(double degrees) {
		double r = degrees % 360.0;
		return r < 0 ? r + 360.0 : r;
	}

	private static double sin(double degrees) {
		return Math.sin(Math.toRadians(degrees));
	}
}
