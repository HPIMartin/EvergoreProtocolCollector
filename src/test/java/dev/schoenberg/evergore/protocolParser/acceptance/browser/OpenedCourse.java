package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.util.List;

public record OpenedCourse(String table, String heading, String text, List<List<String>> readings, List<String> itemRow, Period period, boolean charted) {
	public record Period(String legend, List<String> options, List<String> chosen) {}
}
