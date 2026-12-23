package dev.schoenberg.evergore.protocolParser.acceptance.operator;

import java.net.URLEncoder;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.function.Supplier;

import static dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocol.MINUTE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.APP_ZONE;
import static java.nio.charset.StandardCharsets.UTF_8;

public final class StockQuestions {
	public static final String NEWEST = "/api/v1/stock";
	public static final String MOMENTS = "/api/v1/stock/moments";
	public static final String LAST_FAILURE = "/api/v1/stock/last-failure";
	public static final String WARNINGS = "/api/v1/stock/warnings";
	public static final String COURSE = "/api/v1/stock/course";
	public static final String PHRASES = "the guild's newest stock|the moments of the guild's stock readings|the guild's stock read at \\d{2}\\.\\d{2}\\.\\d{4} \\d{2}:\\d{2}"
			+ "|the guild's stock read at \"[^\"]*\"|the guild's stock read one minute after the start of that collection|the course of \"[^\"]*\" in the guild's stock";

	private static final String COURSE_OF = "the course of \"";
	private static final String IN_THE_GUILDS_STOCK = "\" in the guild's stock";
	private static final String READ_AT = "the guild's stock read at ";
	private static final String ONE_MINUTE_AFTER_THAT_COLLECTION = "the guild's stock read one minute after the start of that collection";

	private StockQuestions() {}

	public static String at(Instant moment) {
		return NEWEST + "?at=" + moment;
	}

	public static String courseOf(String item) {
		return COURSE + "?item=" + URLEncoder.encode(item, UTF_8);
	}

	public static String of(String phrase, Supplier<Instant> startOfThatCollection) {
		if (phrase.equals(ONE_MINUTE_AFTER_THAT_COLLECTION)) {
			return at(startOfThatCollection.get().plus(Duration.ofMinutes(1)));
		}
		if (phrase.startsWith(READ_AT + "\"")) {
			String text = phrase.substring(READ_AT.length() + 1, phrase.length() - 1);
			return NEWEST + "?at=" + URLEncoder.encode(text, UTF_8);
		}
		if (phrase.startsWith(READ_AT)) {
			return at(LocalDateTime.parse(phrase.substring(READ_AT.length()), MINUTE).atZone(APP_ZONE).toInstant());
		}
		if (phrase.startsWith(COURSE_OF)) {
			return courseOf(phrase.substring(COURSE_OF.length(), phrase.length() - IN_THE_GUILDS_STOCK.length()));
		}
		return switch (phrase) {
			case "the guild's newest stock" -> NEWEST;
			case "the moments of the guild's stock readings" -> MOMENTS;
			default -> throw new IllegalArgumentException("The scenario asks for a stock in no way the steps know: " + phrase);
		};
	}
}
