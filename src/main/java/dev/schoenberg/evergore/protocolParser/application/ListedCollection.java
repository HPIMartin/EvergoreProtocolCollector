package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.collection.CollectionKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;

public record ListedCollection(Instant startedAt, CollectionKind kind, Optional<Instant> endedAt, ListedOutcome outcome, List<FailedStep> failedSteps,
		Optional<MovementsAdded> added) {}
