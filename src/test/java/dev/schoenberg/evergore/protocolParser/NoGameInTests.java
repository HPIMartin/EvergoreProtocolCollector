package dev.schoenberg.evergore.protocolParser;

import jakarta.inject.Singleton;

import io.micronaut.context.annotation.Replaces;
import io.micronaut.context.annotation.Requires;

import dev.schoenberg.evergore.protocolParser.acceptance.service.AcceptanceEnvironment;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessionFailed;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessions;
import dev.schoenberg.evergore.protocolParser.dataExtraction.website.SeleniumGameSessions;

@Singleton
@Requires(env = "test")
@Requires(notEnv = AcceptanceEnvironment.NAME)
@Replaces(SeleniumGameSessions.class)
public class NoGameInTests implements GameSessions {
	@Override
	public GameSession open() {
		throw new GameSessionFailed("\"No test opens a browser or reaches the game\"");
	}
}
