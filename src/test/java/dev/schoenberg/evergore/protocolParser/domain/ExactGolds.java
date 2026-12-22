package dev.schoenberg.evergore.protocolParser.domain;

import java.math.BigDecimal;

public class ExactGolds {
	private ExactGolds() {}

	public static ExactGold gold(String amount) {
		return new ExactGold(new BigDecimal(amount).movePointRight(3).longValueExact());
	}
}
