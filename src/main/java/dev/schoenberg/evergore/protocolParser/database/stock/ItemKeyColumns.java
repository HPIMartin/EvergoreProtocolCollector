package dev.schoenberg.evergore.protocolParser.database.stock;

import java.util.Optional;

final class ItemKeyColumns {
	private static final int NO_QUALITY = -1;
	private static final String NO_VARIANT = "";

	private ItemKeyColumns() {}

	static int qualityColumn(Optional<Integer> quality) {
		return quality.orElse(NO_QUALITY);
	}

	static String variantColumn(Optional<String> variant) {
		return variant.orElse(NO_VARIANT);
	}

	static boolean standsForAbsent(Optional<Integer> quality, Optional<String> variant) {
		return quality.filter(column -> column == NO_QUALITY).isPresent() || variant.filter(NO_VARIANT::equals).isPresent();
	}

	static Optional<Integer> qualityOf(int column) {
		return column == NO_QUALITY ? Optional.empty() : Optional.of(column);
	}

	static Optional<String> variantOf(String column) {
		return NO_VARIANT.equals(column) ? Optional.empty() : Optional.of(column);
	}
}
