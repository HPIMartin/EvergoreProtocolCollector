package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import jakarta.inject.Singleton;

import org.openqa.selenium.WebDriver;

import dev.schoenberg.evergore.protocolParser.LogText;
import dev.schoenberg.evergore.protocolParser.Logger;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessionFailed;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessions;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;
import dev.schoenberg.evergore.protocolParser.helper.config.CredentialsConfiguration;
import dev.schoenberg.evergore.protocolParser.helper.selenium.Driver;

@Singleton
public class SeleniumGameSessions implements GameSessions {
	private final Configuration config;
	private final CredentialsConfiguration credentials;
	private final Driver driver;
	private final EvergoreSession session;
	private final Logger logger;

	public SeleniumGameSessions(Configuration config, CredentialsConfiguration credentials, Driver driver, EvergoreSession session, Logger logger) {
		this.config = config;
		this.credentials = credentials;
		this.driver = driver;
		this.session = session;
		this.logger = logger;
	}

	@Override
	public GameSession open() {
		WebDriver webDriver = startBrowser();
		GameSession own = new SeleniumGameSession(webDriver, session, config.server);
		try {
			session.signIn(webDriver, credentials.username().orElseThrow(), credentials.password().orElseThrow(), config.server);
		} catch (RuntimeException e) {
			quit(own);
			throw new GameSessionFailed(LogText.quoted(e.getMessage()));
		}
		return own;
	}

	private WebDriver startBrowser() {
		try {
			return driver.createWebDriver();
		} catch (RuntimeException e) {
			throw new GameSessionFailed(LogText.quoted(e.getMessage()));
		}
	}

	private void quit(GameSession own) {
		try {
			own.close();
		} catch (RuntimeException e) {
			logger.error("Failed to quit the WebDriver", e);
		}
	}
}
