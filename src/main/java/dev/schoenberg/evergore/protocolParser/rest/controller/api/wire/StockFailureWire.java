package dev.schoenberg.evergore.protocolParser.rest.controller.api.wire;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.fasterxml.jackson.annotation.JsonProperty;

public record StockFailureWire(@JsonProperty("failedAt") Instant failedAt) {

	public StockFailureWire {
		failedAt = failedAt == null ? null : failedAt.truncatedTo(ChronoUnit.MILLIS);
	}
}
