package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.application.LastRunStatus;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.StockFailureWire;

import static org.assertj.core.api.Assertions.assertThat;

class StockControllerLastFailureTest {
	private final StockController tested = new StockController(null, new LastRunStatus(), null);

	@Test
	void givesNoMomentWhileNoReadingFailed() {
		StockFailureWire failure = tested.lastFailure();

		assertThat(failure.failedAt()).isNull();
	}
}
