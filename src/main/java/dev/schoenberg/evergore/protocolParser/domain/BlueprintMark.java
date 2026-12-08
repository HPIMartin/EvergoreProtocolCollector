package dev.schoenberg.evergore.protocolParser.domain;

public final class BlueprintMark {
	public static final String MARK = " (Plan)";

	private BlueprintMark() {}

	public static boolean isMarked(String ingameName) {
		return ingameName.endsWith(MARK);
	}

	public static String withoutMark(String ingameName) {
		if (isMarked(ingameName)) {
			return ingameName.substring(0, ingameName.length() - MARK.length());
		}
		return ingameName;
	}
}
