package dev.schoenberg.evergore.protocolParser.domain;

import static java.lang.Math.addExact;
import static java.lang.Math.multiplyExact;
import static java.lang.Math.subtractExact;

public record ExactGold(long thousandths) {
	public static final ExactGold NOTHING = new ExactGold(0);

	private static final int THOUSANDTHS_PER_GOLD = 1000;
	private static final int HALF_A_GOLD = THOUSANDTHS_PER_GOLD / 2;
	private static final int HUNDRED_PERCENT = 100;

	public static ExactGold ofWholeGold(long gold) {
		return new ExactGold(multiplyExact(gold, THOUSANDTHS_PER_GOLD));
	}

	public ExactGold plus(ExactGold other) {
		return new ExactGold(addExact(thousandths, other.thousandths));
	}

	public ExactGold minus(ExactGold other) {
		return new ExactGold(subtractExact(thousandths, other.thousandths));
	}

	public ExactGold times(int factor) {
		return new ExactGold(multiplyExact(thousandths, factor));
	}

	public ExactGold percent(int percentage) {
		long hundredfold = multiplyExact(thousandths, percentage);
		if (hundredfold % HUNDRED_PERCENT != 0) {
			throw new ArithmeticException(percentage + " % of " + thousandths + " thousandths of a gold is no whole number of thousandths");
		}
		return new ExactGold(hundredfold / HUNDRED_PERCENT);
	}

	public ExactGold excessOver(ExactGold other) {
		return thousandths > other.thousandths ? minus(other) : NOTHING;
	}

	public long inWholeGold() {
		return addExact(thousandths, thousandths < 0 ? -HALF_A_GOLD : HALF_A_GOLD) / THOUSANDTHS_PER_GOLD;
	}
}
