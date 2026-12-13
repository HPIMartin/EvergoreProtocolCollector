package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.SERVER;

public class SeleniumGameSession implements GameSession {
	private static final String SIGNED_IN_PROBE_PAGE = "bank_guild";

	private final WebDriver driver;
	private final EvergoreSession session;
	private final String server;

	public SeleniumGameSession(WebDriver driver, EvergoreSession session, String server) {
		this.driver = driver;
		this.session = session;
		this.server = server;
	}

	@Override
	public String pageText(String page) {
		session.openPage(driver, pageUrl(page));
		return driver.findElement(By.tagName("body")).getText();
	}

	private String pageUrl(String page) {
		return SERVER + "/" + server + "?page=" + page;
	}

	@Override
	public boolean usable() {
		try {
			session.openPage(driver, pageUrl(SIGNED_IN_PROBE_PAGE));
			return true;
		} catch (RuntimeException e) {
			return false;
		}
	}

	@Override
	public void close() {
		driver.quit();
	}
}
