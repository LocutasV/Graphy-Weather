package net.gitsaibot.af.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.Instant;

public class AfMoonTest {

	private static double angleAt(String iso) {
		return AfMoon.phaseAngle(Instant.parse(iso).toEpochMilli());
	}

	/** Distance in degrees to a target angle, across the 0/360 boundary. */
	private static double distance(double angle, double target) {
		double d = Math.abs(AfMoon.normalize(angle - target));
		return Math.min(d, 360.0 - d);
	}

	@Test
	public void newMoonsAreNearZero() {
		// New moons (UT): 9 Dec 2026 00:52, 7 Jan 2027 20:24, 18 Jan 2026 19:52
		assertTrue(distance(angleAt("2026-12-09T00:52:00Z"), 0) < 1.0);
		assertTrue(distance(angleAt("2027-01-07T20:24:00Z"), 0) < 1.0);
		assertTrue(distance(angleAt("2026-01-18T19:52:00Z"), 0) < 1.0);
	}

	@Test
	public void fullMoonIsNear180() {
		// Full moon (UT): 3 Jan 2026 10:03
		assertTrue(distance(angleAt("2026-01-03T10:03:00Z"), 180) < 1.0);
	}

	@Test
	public void phaseIndexes() {
		assertEquals(0, AfMoon.phaseIndex(0.0));
		assertEquals(0, AfMoon.phaseIndex(350.0));
		assertEquals(1, AfMoon.phaseIndex(45.0));
		assertEquals(2, AfMoon.phaseIndex(90.0));
		assertEquals(4, AfMoon.phaseIndex(180.0));
		assertEquals(6, AfMoon.phaseIndex(270.0));
		assertEquals(7, AfMoon.phaseIndex(320.0));
		// 13 Dec 2026, evening: waxing crescent
		assertEquals(1, AfMoon.phaseIndex(Instant.parse("2026-12-13T17:30:00Z").toEpochMilli()));
	}
}
