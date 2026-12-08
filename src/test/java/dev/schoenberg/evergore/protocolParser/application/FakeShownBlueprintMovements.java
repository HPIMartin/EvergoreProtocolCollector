package dev.schoenberg.evergore.protocolParser.application;

import java.util.List;

import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageEntry;

class FakeShownBlueprintMovements implements ShownBlueprintMovements {
	private List<StorageEntry> shown = List.of();

	@Override
	public List<StorageEntry> all() {
		return shown;
	}

	@Override
	public void replaceWith(List<StorageEntry> movements) {
		shown = movements;
	}
}
