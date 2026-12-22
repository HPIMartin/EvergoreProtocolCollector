package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import jakarta.inject.Singleton;

import dev.schoenberg.evergore.protocolParser.Logger;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PageContents;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PageSource;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.SERVER;
import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.STORAGE_ENTRY_PATTERN;
import static java.util.Arrays.asList;

@Singleton
public class SeleniumPageSource implements PageSource {

	private final Configuration config;
	private final Logger logger;

	public SeleniumPageSource(Configuration config, Logger logger) {
		this.config = config;
		this.logger = logger;
	}

	@Override
	public PageContents load(Optional<GameSession> handedIn) {
		Optional<GameSession> usable = handedIn.filter(GameSession::usable);
		if (usable.isEmpty()) {
			IllegalStateException failure = new IllegalStateException("No game session, so the scrape reaches no protocol entries");
			logger.error("Failed to scrape Evergore", failure);
			throw failure;
		}
		try {
			List<String> bank = loadContent(usable.get(), "guild_protocol&selection=2");
			List<String> storage = loadContent(usable.get(), "town_protocol&selection=3");
			return new PageContents(storage, bank);
		} catch (RuntimeException e) {
			logger.error("Failed to scrape Evergore", e);
			throw e;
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
		return lines.stream().anyMatch(line -> line.matches(STORAGE_ENTRY_PATTERN));
	}

	private String loadStoragePage(GameSession game, int page, String protocol) {
		logger.info("Waiting for: " + SERVER + "/" + config.server + "?page=" + protocol + "&pos=" + page);
		return game.pageText(protocol + "&pos=" + page);
	}
}
