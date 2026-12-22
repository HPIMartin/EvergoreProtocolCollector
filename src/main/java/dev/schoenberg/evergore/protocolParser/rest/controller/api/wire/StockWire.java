package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockPageShowing;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockReading;

public record StockWire(@JsonProperty("readAt") Instant readAt, @JsonProperty("gildenkasse") long gildenkasse, @JsonProperty("holdings") List<StockHoldingWire> holdings) {

	public static StockWire of(StockReading reading, StockPageShowing showing) {
		return new StockWire(reading.readAt(), reading.gildenkasse(), reading.holdings().stream().map(holding -> StockHoldingWire.of(holding, showing)).toList());
	}
}
