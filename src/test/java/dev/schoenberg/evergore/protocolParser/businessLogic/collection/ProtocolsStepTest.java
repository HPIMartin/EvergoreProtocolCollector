package dev.schoenberg.evergore.protocolParser.businessLogic.collection;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class ProtocolsStepTest {
	private static final Instant AT = Instant.parse("2026-01-02T05:02:00Z");

	@Test
	void refusesStoredProtocolsWithoutTheMovementsTheyAdded() {
		Throwable refusal = catchThrowable(() -> new ProtocolsStep(ProtocolsOutcome.STORED, AT, Optional.empty()));

		assertThat(refusal).isInstanceOf(IllegalArgumentException.class);
	}

	@ParameterizedTest
	@EnumSource(value = ProtocolsOutcome.class, names = {"NOT_READ", "NOT_STORED"})
	void refusesMovementsAddedWhereTheProtocolsWereNotStored(ProtocolsOutcome outcome) {
		Throwable refusal = catchThrowable(() -> new ProtocolsStep(outcome, AT, Optional.of(new MovementsAdded(1, 1))));

		assertThat(refusal).isInstanceOf(IllegalArgumentException.class);
	}
}
