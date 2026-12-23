package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.util.Optional;

public record CourseItem(String name, Optional<Integer> quality, Optional<String> variant) {
	public String label() {
		return ThresholdEntering.labelOf(name, quality, variant);
	}
}
