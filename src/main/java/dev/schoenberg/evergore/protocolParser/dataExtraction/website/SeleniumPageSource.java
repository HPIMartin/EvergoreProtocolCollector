package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import jakarta.inject.Singleton;

import dev.schoenberg.evergore.protocolParser.Logger;
import dev.schoenberg.evergore.protocolParser.application.GameSessionHolder;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessionFailed;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessions;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PageContents;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PageSource;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.LAGER_EINTRAG_START;
import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.SERVER;
import static java.util.Arrays.asList;

@Singleton
public class SeleniumPageSource implements PageSource {

	private final Configuration config;
	private final GameSessions sessions;
	private final GameSessionHolder holder;
	private final Logger logger;

	public SeleniumPageSource(Configuration config, GameSessions sessions, GameSessionHolder holder, Logger logger) {
		this.config = config;
		this.sessions = sessions;
		this.holder = holder;
		this.logger = logger;
	}

	@Override
	public PageContents load() {
		Optional<GameSession> held = holder.current().filter(GameSession::usable);
		GameSession game = held.orElseGet(this::openOwnSession);
		try {
			List<String> bank = loadContent(game, "guild_protocol&selection=2");
			List<String> lager = loadContent(game, "town_protocol&selection=3");

			return new PageContents(lager, bank);
		} catch (RuntimeException e) {
			logger.error("Failed to scrape Evergore", e);
			throw e;
		} finally {
			if (held.isEmpty()) {
				quit(game);
			}
		}
	}

	private GameSession openOwnSession() {
		try {
			return sessions.open();
		} catch (GameSessionFailed e) {
			logger.warn("Evergore login failed, so the scrape reaches no protocol entries: " + e.reason());
			IllegalStateException failure = new IllegalStateException("Evergore login failed: " + e.reason());
			logger.error("Failed to scrape Evergore", failure);
			throw failure;
		}
	}

	private void quit(GameSession game) {
		try {
			game.close();
		} catch (RuntimeException e) {
			logger.error("Failed to quit the WebDriver", e);
		}
	}

	private List<String> loadContent(GameSession game, String protocol) {
		List<String> content = new ArrayList<>();
		int page = 1;
		boolean hasContent = true;
		do {
			String text = loadStoragePage(game, page, protocol);
			List<String> lines = asList(text.split("\n"));
			hasContent = checkForContent(lines);
			if (hasContent) {
				content.addAll(lines);
			}
			page++;
		} while (hasContent);
		return content;
	}

	private boolean checkForContent(List<String> lines) {
		return lines.stream().anyMatch(line -> line.matches(LAGER_EINTRAG_START));
	}

	private String loadStoragePage(GameSession game, int page, String protocol) {
		logger.info("Waiting for: " + SERVER + "/" + config.server + "?page=" + protocol + "&pos=" + page);
		return game.pageText(protocol + "&pos=" + page);
	}
}
