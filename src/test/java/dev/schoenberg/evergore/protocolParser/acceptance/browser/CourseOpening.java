package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.util.List;

import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;

import static org.assertj.core.api.Assertions.assertThat;

public final class CourseOpening {
	private static final String STOCK_PAGE = "/stock";
	private static final String SETTLED = "(() => { const course = document.querySelector('[data-testid=stock-course]');"
			+ " return course !== null && course.querySelector('[data-testid=status-panel][data-variant=loading]') === null })()";
	private static final String CLOSED = "document.querySelector('[data-testid=stock-course]') === null";

	private final MemberBrowser browser;

	CourseOpening(MemberBrowser browser) {
		this.browser = browser;
	}

	public void open(CoursePlace place, CourseItem item) {
		if (!onTheStockPage()) {
			browser.opening().open(STOCK_PAGE);
		}
		List<WebElement> buttons = browser.driver().findElements(By.cssSelector("[data-testid=" + place.tableId() + "] button[aria-label='Verlauf von " + item.label() + "']"));
		assertThat(buttons).as("the buttons that open the course of %s in %s", item.label(), place).hasSize(1);
		buttons.getFirst().click();
		browser.awaitUntil(SETTLED);
	}

	public void close() {
		List<WebElement> buttons = browser.driver().findElements(By.cssSelector("[data-testid=stock-course] [data-testid=stock-course-close]"));
		assertThat(buttons).as("the buttons that close the open course").hasSize(1);
		buttons.getFirst().click();
		browser.awaitUntil(CLOSED);
	}

	private boolean onTheStockPage() {
		String reached = browser.lastReachedUrl();
		return reached != null && reached.endsWith(STOCK_PAGE);
	}
}
