package dev.schoenberg.evergore.protocolParser.dataExtraction;

public class GameSessionFailed extends RuntimeException {
	private final String reason;

	public GameSessionFailed(String quotedReason) {
		super("Evergore login failed: " + quotedReason);
		this.reason = quotedReason;
	}

	public String reason() {
		return reason;
	}
}
