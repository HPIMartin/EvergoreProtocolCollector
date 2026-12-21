package dev.schoenberg.evergore.protocolParser.businessLogic.stock;

public record RestockThreshold(StockItem item, int threshold) {
	public static final int LEAST = 1;
	public static final int MOST = 1_000_000;

	public RestockThreshold {
		if (!accepts(threshold)) {
			throw new IllegalArgumentException("A threshold is a whole number from " + LEAST + " to " + MOST + ", not " + threshold);
		}
	}

	public static boolean accepts(long value) {
		return value >= LEAST && value <= MOST;
	}
}
