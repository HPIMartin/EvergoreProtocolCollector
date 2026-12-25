package dev.schoenberg.evergore.protocolParser.businessLogic.collection;

import java.time.Instant;
import java.util.Optional;

public record ProtocolsStep(ProtocolsOutcome outcome, Instant at, Optional<MovementsAdded> added) {
	public ProtocolsStep {
		if (added.isPresent() != (outcome == ProtocolsOutcome.STORED)) {
			throw new IllegalArgumentException("Movements are added exactly where the protocols were stored, not where they were " + outcome);
		}
	}

	public static ProtocolsStep stored(Instant at, MovementsAdded added) {
		return new ProtocolsStep(ProtocolsOutcome.STORED, at, Optional.of(added));
	}

	public static ProtocolsStep notRead(Instant at) {
		return new ProtocolsStep(ProtocolsOutcome.NOT_READ, at, Optional.empty());
	}

	public static ProtocolsStep notStored(Instant at) {
		return new ProtocolsStep(ProtocolsOutcome.NOT_STORED, at, Optional.empty());
	}
}
