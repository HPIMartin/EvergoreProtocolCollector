package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.zone.ZoneOffsetTransition;
import java.util.List;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.APP_ZONE;

public record StockCourse(List<StockCourseReading> readings) {
	private static final int RECENT_DAYS = 30;

	public StockCourse {
		if (readings.isEmpty()) {
			throw new IllegalArgumentException("A course holds at least one reading");
		}
		readings = List.copyOf(readings);
	}

	public Instant recentFrom() {
		LocalDateTime wallClock = readings.getFirst().readAt().atZone(APP_ZONE).toLocalDateTime().minusDays(RECENT_DAYS);
		ZoneOffsetTransition skipped = APP_ZONE.getRules().getTransition(wallClock);
		return skipped != null && skipped.isGap() ? skipped.getInstant() : wallClock.atZone(APP_ZONE).toInstant();
	}
}
