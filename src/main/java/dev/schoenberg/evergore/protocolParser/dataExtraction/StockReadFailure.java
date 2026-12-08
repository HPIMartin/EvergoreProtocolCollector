package dev.schoenberg.evergore.protocolParser.dataExtraction;

import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.LogText;

public class StockReadFailure extends RuntimeException {
	private final StockPart part;
	private final Optional<String> row;

	public StockReadFailure(StockPart part, Optional<String> row) {
		super(row.map(text -> part + ", the row " + LogText.quoted(text)).orElse(part.toString()));
		this.part = part;
		this.row = row;
	}

	public StockPart part() {
		return part;
	}

	public Optional<String> row() {
		return row;
	}
}
