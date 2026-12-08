package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.SERVER;

public class SeleniumGameSession implements GameSession {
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
		session.openPage(driver, SERVER + "/" + server + "?page=" + page);
		return driver.findElement(By.tagName("body")).getText();
	}

	@Override
	public boolean usable() {
		try {
			driver.getCurrentUrl();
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
