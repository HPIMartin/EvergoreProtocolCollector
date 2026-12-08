package dev.schoenberg.evergore.protocolParser.domain;

public final class BlueprintMark {
	private static final String MARK = " (Plan)";

	private BlueprintMark() {}

	public static String withoutMark(String ingameName) {
		if (ingameName.endsWith(MARK)) {
			return ingameName.substring(0, ingameName.length() - MARK.length());
		}
		return ingameName;
	}
}
