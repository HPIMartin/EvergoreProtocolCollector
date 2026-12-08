package dev.schoenberg.evergore.protocolParser.application;

import java.util.List;

import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageEntry;

public interface ShownBlueprintMovements {
	List<StorageEntry> all();

	void replaceWith(List<StorageEntry> movements);
}
