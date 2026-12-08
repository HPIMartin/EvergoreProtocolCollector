package dev.schoenberg.evergore.protocolParser.acceptance.operator;

import java.util.Optional;

public record StockAsker(Optional<String> member) {
	private static final String LOGIN_ENDING = "'s login";
	public static final String PHRASES = "the admin key|\\p{L}+'s login";

	public static StockAsker of(String phrase) {
		if (phrase.endsWith(LOGIN_ENDING)) {
			return new StockAsker(Optional.of(phrase.substring(0, phrase.length() - LOGIN_ENDING.length())));
		}
		return new StockAsker(Optional.empty());
	}

	public Answer asks(StockRequests requests, String address) {
		return member.map(name -> requests.asTheMember(name, address)).orElseGet(() -> requests.asTheOperator(address));
	}
}
