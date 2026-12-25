package dev.schoenberg.evergore.protocolParser.businessLogic.collection;

import java.time.Instant;

public record Step<O extends Enum<O>>(O outcome, Instant at) {}
