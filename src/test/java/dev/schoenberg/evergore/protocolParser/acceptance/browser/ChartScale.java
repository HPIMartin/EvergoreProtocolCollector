package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.time.Duration;
import java.time.LocalDateTime;

public final class ChartScale {
	private static final double WHOLE = 100.0;

	private final LocalDateTime first;
	private final long minutesBetween;
	private final int highest;

	public ChartScale(LocalDateTime first, LocalDateTime last, int highest) {
		this.first = first;
		this.minutesBetween = Duration.between(first, last).toMinutes();
		this.highest = highest;
	}

	public LocalDateTime momentAt(String percentFromTheLeft) {
		return first.plusMinutes(Math.round(minutesBetween * percentOf(percentFromTheLeft) / WHOLE));
	}

	public int quantityAt(String percentFromTheTop) {
		double fromTheTop = percentOf(percentFromTheTop);
		if (highest == 0 && fromTheTop != WHOLE) {
			throw new IllegalStateException("A place at " + percentFromTheTop + " reads no quantity where the chart names no top quantity: only the foot, 100%, is 0");
		}
		return (int) Math.round(highest * (WHOLE - fromTheTop) / WHOLE);
	}

	static double percentOf(String text) {
		return Double.parseDouble(text.substring(0, text.length() - 1));
	}
}
