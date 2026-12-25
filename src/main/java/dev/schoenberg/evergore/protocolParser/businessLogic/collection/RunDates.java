package dev.schoenberg.evergore.protocolParser.businessLogic.collection;

import java.time.Instant;
import java.util.Optional;

public record RunDates(Optional<Instant> lastSuccessfulScrape, Optional<Instant> lastScrapeFailure, Optional<Instant> lastSuccessfulRecompute,
		Optional<Instant> lastRecomputeFailure, Optional<Instant> lastStockReadingFailure) {
	public static RunDates none() {
		return new RunDates(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
	}
}
