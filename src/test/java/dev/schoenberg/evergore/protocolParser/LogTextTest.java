package dev.schoenberg.evergore.protocolParser;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

class LogTextTest {
	private static final String E0001 = new String(Character.toChars(0xE0001));
	private static final String GRINNING_FACE = new String(Character.toChars(0x1F600));

	static Stream<Arguments> valuesWithTheirQuotedText() {
		return Stream
				.of(Arguments.of("Aurora", "\"Aurora\""), Arguments.of("Au\\rora", "\"Au\\\\rora\""), Arguments.of("Au\"rora", "\"Au\\\"rora\""),
						Arguments.of("Au\nrora", "\"Au\\u000arora\""), Arguments.of("Au\rrora", "\"Au\\u000drora\""), Arguments.of("Au\0rora", "\"Au\\u0000rora\""),
						Arguments.of("Au\trora", "\"Au\\u0009rora\""), Arguments.of("Au\u0085rora", "\"Au\\u0085rora\""), Arguments.of("Au\u2028rora", "\"Au\\u2028rora\""),
						Arguments.of("Au\u2029rora", "\"Au\\u2029rora\""), Arguments.of("Au\u202Erora", "\"Au\\u202erora\""), Arguments.of("Au\u200Brora", "\"Au\\u200brora\""),
						Arguments.of("Au\uFEFFrora", "\"Au\\ufeffrora\""), Arguments.of("Au" + E0001 + "rora", "\"Au\\udb40\\udc01rora\""),
						Arguments.of("Au\uD800rora", "\"Au\\ud800rora\""), Arguments.of("Jäger Straße", "\"Jäger Straße\""),
						Arguments.of("Aurora " + GRINNING_FACE, "\"Aurora " + GRINNING_FACE + "\""), Arguments.of("", "\"\""), Arguments.of("A\\\"\nB", "\"A\\\\\\\"\\u000aB\""),
						Arguments.of("Au\u007Frora", "\"Au\\u007frora\""), Arguments.of("Au\u0080rora", "\"Au\\u0080rora\""), Arguments.of("Au\u009Brora", "\"Au\\u009brora\""),
						Arguments.of("Au\u009Frora", "\"Au\\u009frora\""), Arguments.of("Au\uDC00rora", "\"Au\\udc00rora\""),
						Arguments.of("Au\uDC00\uD800rora", "\"Au\\udc00\\ud800rora\""), Arguments.of("Au~rora", "\"Au~rora\""), Arguments.of("Au\u00A0rora", "\"Au\u00A0rora\""));
	}

	@ParameterizedTest
	@MethodSource("valuesWithTheirQuotedText")
	void writesAValueInQuotesWithEachCharacterThatCouldForgeOrReorderALineEscaped(String value, String quoted) {
		String text = LogText.quoted(value);

		assertThat(text).isEqualTo(quoted);
	}

	@Test
	void writesNullAsTheBareWordSoItDiffersFromTheTextNull() {
		String nothing = LogText.quoted(null);
		String theWord = LogText.quoted("null");

		assertThat(nothing).isEqualTo("null");
		assertThat(theWord).isEqualTo("\"null\"");
	}
}
