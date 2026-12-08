package dev.schoenberg.evergore.protocolParser.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageEntry;

class FakeShownBlueprintMovements implements ShownBlueprintMovements {
	private List<StorageEntry> shown = List.of();
	private Optional<Instant> legacyUntil = Optional.empty();

	@Override
	public List<StorageEntry> all() {
		return shown;
	}

	@Override
	public void replaceWith(List<StorageEntry> movements) {
		shown = movements;
	}

	@Override
	public Optional<Instant> legacyUntil() {
		return legacyUntil;
	}

	@Override
	public void rememberLegacyUntil(Instant newestStored) {
		if (legacyUntil.isEmpty()) {
			legacyUntil = Optional.of(newestStored);
		}
	}
}
