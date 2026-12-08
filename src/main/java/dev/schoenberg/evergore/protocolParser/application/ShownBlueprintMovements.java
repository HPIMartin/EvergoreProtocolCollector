package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageEntry;

public interface ShownBlueprintMovements {
	List<StorageEntry> all();

	void replaceWith(List<StorageEntry> movements);

	Optional<Instant> legacyUntil();

	void rememberLegacyUntil(Instant newestStored);
}
