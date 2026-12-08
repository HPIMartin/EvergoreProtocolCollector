package dev.schoenberg.evergore.protocolParser.acceptance.operator;

public final class StockQuestions {
	public static final String NEWEST = "/api/v1/stock";
	public static final String MOMENTS = "/api/v1/stock/moments";
	public static final String PHRASES = "the guild's newest stock|the moments of the guild's stock readings";

	private StockQuestions() {}

	public static String of(String phrase) {
		return switch (phrase) {
			case "the guild's newest stock" -> NEWEST;
			case "the moments of the guild's stock readings" -> MOMENTS;
			default -> throw new IllegalArgumentException("The scenario asks for a stock in no way the steps know: " + phrase);
		};
	}
}
