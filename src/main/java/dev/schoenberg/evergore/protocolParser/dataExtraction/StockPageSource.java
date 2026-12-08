package dev.schoenberg.evergore.protocolParser.dataExtraction;

import java.util.Optional;

public interface StockPageSource {
	StockPages load(Optional<GameSession> handedIn);
}
