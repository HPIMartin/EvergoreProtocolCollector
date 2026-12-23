package dev.schoenberg.evergore.protocolParser.acceptance.browser;

public enum CoursePlace {
	STADTLAGER("stadtlager"),
	GILDENLAGER("gildenlager"),
	NACHKAUFEN("warnings");

	private final String tableId;

	CoursePlace(String tableId) {
		this.tableId = tableId;
	}

	public String tableId() {
		return tableId;
	}
}
