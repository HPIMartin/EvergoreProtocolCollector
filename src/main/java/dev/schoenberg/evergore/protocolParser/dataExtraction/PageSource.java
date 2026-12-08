package dev.schoenberg.evergore.protocolParser.dataExtraction;

import java.util.Optional;

public interface PageSource {
	PageContents load(Optional<GameSession> handedIn);
}
