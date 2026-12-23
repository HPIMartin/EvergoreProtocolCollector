package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockCourse;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockReading;

public class NewestStockReading implements StockReadings {
	private static final Instant READ_AT = Instant.parse("2026-01-04T04:00:00Z");

	private Optional<StockReading> newest = Optional.empty();

	public void holds(StockHolding... holdings) {
		newest = Optional.of(new StockReading(READ_AT, 0L, List.of(holdings)));
	}

	public void holdsNothing() {
		newest = Optional.empty();
	}

	@Override
	public void keep(StockReading reading) {
		newest = Optional.of(reading);
	}

	@Override
	public Optional<StockReading> newest() {
		return newest;
	}

	@Override
	public Optional<StockReading> at(Instant readAt) {
		return newest.filter(reading -> reading.readAt().equals(readAt));
	}

	@Override
	public List<Instant> moments() {
		return newest.map(reading -> List.of(reading.readAt())).orElse(List.of());
	}

	@Override
	public Optional<StockCourse> courseOf(StockItem item) {
		return Optional.empty();
	}
}
