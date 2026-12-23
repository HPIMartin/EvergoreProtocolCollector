package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockCourse;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockReading;

public interface StockReadings {
	void keep(StockReading reading);

	Optional<StockReading> newest();

	Optional<StockReading> at(Instant readAt);

	List<Instant> moments();

	Optional<StockCourse> courseOf(StockItem item);
}
