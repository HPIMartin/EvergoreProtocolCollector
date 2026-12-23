package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import java.util.Optional;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.helper.selenium.BrowserProcess;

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
			return session.opensPageSignedIn(driver, pageUrl(SIGNED_IN_PROBE_PAGE));
		} catch (RuntimeException e) {
			return false;
		}
	}

	@Override
	public void close() {
		Optional<ProcessHandle> browser = BrowserProcess.of(driver);
		driver.quit();
		if (browser.filter(ProcessHandle::isAlive).isPresent()) {
			throw new IllegalStateException("The browser still runs after its session was quit");
		}
	}
}
