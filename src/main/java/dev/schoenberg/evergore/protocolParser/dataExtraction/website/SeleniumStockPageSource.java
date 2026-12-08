package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import jakarta.inject.Singleton;

import org.openqa.selenium.WebDriver;

import dev.schoenberg.evergore.protocolParser.LogText;
import dev.schoenberg.evergore.protocolParser.Logger;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPageSource;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPages;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPart;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockReadFailure;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.StockPaging;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;
import dev.schoenberg.evergore.protocolParser.helper.config.CredentialsConfiguration;
import dev.schoenberg.evergore.protocolParser.helper.selenium.Driver;

@Singleton
public class SeleniumStockPageSource implements StockPageSource {
	private static final String STADTLAGER_PAGES = "stock_out_town&selection=0&pos=";
	private static final String GILDENLAGER_PAGES = "stock_out_guild&selection=0&pos=";
	private static final String GUILD_BANK_PAGE = "bank_guild";

	private final Configuration config;
	private final CredentialsConfiguration credentials;
	private final Driver driver;
	private final EvergoreSession session;
	private final Logger logger;

	public SeleniumStockPageSource(Configuration config, CredentialsConfiguration credentials, Driver driver, EvergoreSession session, Logger logger) {
		this.config = config;
		this.credentials = credentials;
		this.driver = driver;
		this.session = session;
		this.logger = logger;
	}

	@Override
	public StockPages load(Optional<GameSession> handedIn) {
		Optional<GameSession> usable = handedIn.filter(GameSession::usable);
		GameSession gameSession = usable.orElseGet(this::openOwnSession);
		try {
			List<String> stadtlager = storagePages(gameSession, STADTLAGER_PAGES, StockPart.STADTLAGER);
			List<String> gildenlager = storagePages(gameSession, GILDENLAGER_PAGES, StockPart.GILDENLAGER);
			return new StockPages(stadtlager, gildenlager, page(gameSession, GUILD_BANK_PAGE, StockPart.GILDENKASSE));
		} finally {
			if (usable.isEmpty()) {
				quit(gameSession);
			}
		}
	}

	private GameSession openOwnSession() {
		WebDriver webDriver = startBrowser();
		GameSession own = new SeleniumGameSession(webDriver, session, config.server);
		try {
			session.signIn(webDriver, credentials.username().orElseThrow(), credentials.password().orElseThrow(), config.server);
		} catch (RuntimeException e) {
			quit(own);
			throw wholeStockFailed(e);
		}
		return own;
	}

	private WebDriver startBrowser() {
		try {
			return driver.createWebDriver();
		} catch (RuntimeException e) {
			throw wholeStockFailed(e);
		}
	}

	private StockReadFailure wholeStockFailed(RuntimeException cause) {
		logger.warn("Evergore login failed, so the stock reading reaches no page: " + LogText.quoted(cause.getMessage()));
		return new StockReadFailure(StockPart.STOCK, Optional.empty());
	}

	private List<String> storagePages(GameSession gameSession, String pagesName, StockPart part) {
		List<String> pages = new ArrayList<>();
		pages.add(page(gameSession, pagesName + 1, part));
		int total = StockPaging.totalOn(pages.getFirst()).orElseThrow(() -> new StockReadFailure(part, Optional.empty()));
		for (int position = 2; position <= StockPaging.pagesFor(total); position++) {
			pages.add(page(gameSession, pagesName + position, part));
		}
		return pages;
	}

	private String page(GameSession gameSession, String page, StockPart part) {
		try {
			return gameSession.pageText(page);
		} catch (RuntimeException e) {
			logger.warn("Evergore stock page did not load: " + LogText.quoted(e.getMessage()));
			throw new StockReadFailure(part, Optional.empty());
		}
	}

	private void quit(GameSession gameSession) {
		try {
			gameSession.close();
		} catch (RuntimeException e) {
			logger.error("Failed to quit the WebDriver", e);
		}
	}
}
