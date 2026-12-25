package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.Optional;

public interface RunningCollection {
	Optional<Instant> runningSince();
}
