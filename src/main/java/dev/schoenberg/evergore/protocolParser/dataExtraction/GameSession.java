package dev.schoenberg.evergore.protocolParser.dataExtraction;

public interface GameSession {
	String pageText(String page);

	boolean usable();

	void close();
}
