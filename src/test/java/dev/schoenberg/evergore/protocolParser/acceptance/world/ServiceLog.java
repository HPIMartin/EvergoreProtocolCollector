package dev.schoenberg.evergore.protocolParser.acceptance.world;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

public class ServiceLog {
	private static final String ADMIN_KEY_ANNOUNCEMENT = "Console admin key, valid until the next restart: ";
	private static final Pattern LINE_TERMINATOR = Pattern.compile("\\r\\n|[\\n\\r\\u0085\\u2028\\u2029]");

	private final List<String> lines = new CopyOnWriteArrayList<>();

	public void write(String message) {
		lines.addAll(List.of(LINE_TERMINATOR.split(message)));
	}

	public List<String> lines() {
		return List.copyOf(lines);
	}

	public String adminKeyNamed() {
		return lines()
				.stream()
				.filter(line -> line.startsWith(ADMIN_KEY_ANNOUNCEMENT))
				.reduce((earlier, later) -> later)
				.map(line -> line.substring(ADMIN_KEY_ANNOUNCEMENT.length()))
				.orElseThrow(() -> new AssertionError("The service's log names no admin key"));
	}
}
