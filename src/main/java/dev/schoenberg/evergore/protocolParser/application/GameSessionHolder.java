package dev.schoenberg.evergore.protocolParser.application;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import dev.schoenberg.evergore.protocolParser.Logger;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessionFailed;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessions;

public class GameSessionHolder {
	private final GameSessions sessions;
	private final Logger logger;
	private final AtomicReference<GameSession> held = new AtomicReference<>();

	public GameSessionHolder(GameSessions sessions, Logger logger) {
		this.sessions = sessions;
		this.logger = logger;
	}

	public void open() {
		close();
		try {
			held.set(sessions.open());
		} catch (GameSessionFailed e) {
			held.set(null);
			logger.warn("No game session was opened, so the protocols are not read and the stock reading signs in on its own: " + e.reason());
		}
	}

	public Optional<GameSession> current() {
		return Optional.ofNullable(held.get());
	}

	public void close() {
		GameSession closing = held.getAndSet(null);
		if (closing == null) {
			return;
		}
		try {
			closing.close();
		} catch (RuntimeException e) {
			logger.error("Failed to close the game session", e);
		}
	}
}
