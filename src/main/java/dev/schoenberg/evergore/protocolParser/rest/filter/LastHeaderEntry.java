package dev.schoenberg.evergore.protocolParser.rest.filter;

import java.util.List;
import java.util.Optional;

import io.micronaut.http.HttpRequest;

final class LastHeaderEntry {
	private static final char ENTRY_SEPARATOR = ',';

	private LastHeaderEntry() {}

	static Optional<String> of(HttpRequest<?> request, String header) {
		List<String> lines = request.getHeaders().getAll(header);
		if (lines.isEmpty()) {
			return Optional.empty();
		}
		String lastLine = lines.getLast();
		return Optional.of(withoutPadding(lastLine.substring(lastLine.lastIndexOf(ENTRY_SEPARATOR) + 1)));
	}

	private static String withoutPadding(String entry) {
		int start = 0;
		int end = entry.length();
		while (start < end && isPadding(entry.charAt(start))) {
			start++;
		}
		while (end > start && isPadding(entry.charAt(end - 1))) {
			end--;
		}
		return entry.substring(start, end);
	}

	private static boolean isPadding(char character) {
		return character == ' ' || character == '\t';
	}
}
