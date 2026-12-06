package dev.schoenberg.evergore.protocolParser;

public final class LogText {
	private static final String NULL_WORD = "null";

	private LogText() {}

	public static String quoted(String value) {
		if (value == null) {
			return NULL_WORD;
		}
		StringBuilder quoted = new StringBuilder("\"");
		value.codePoints().forEach(codePoint -> append(quoted, codePoint));
		return quoted.append('"').toString();
	}

	private static void append(StringBuilder quoted, int codePoint) {
		if (codePoint == '\\' || codePoint == '"') {
			quoted.append('\\').appendCodePoint(codePoint);
		} else if (isControlSeparatorFormatOrLoneSurrogate(codePoint)) {
			for (char unit : Character.toChars(codePoint)) {
				quoted.append(String.format("\\u%04x", (int) unit));
			}
		} else {
			quoted.appendCodePoint(codePoint);
		}
	}

	private static boolean isControlSeparatorFormatOrLoneSurrogate(int codePoint) {
		int type = Character.getType(codePoint);
		return Character.isISOControl(codePoint) || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR || type == Character.FORMAT
				|| type == Character.SURROGATE;
	}
}
