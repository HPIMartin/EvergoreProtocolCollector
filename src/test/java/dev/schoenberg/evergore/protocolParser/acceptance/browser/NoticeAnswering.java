package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.ScriptTimeoutException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.support.ui.WebDriverWait;

public final class NoticeAnswering {
	private static final String NOTICE_GONE = "document.querySelector('[data-testid=usage-notice]') === null";
	private static final String NOTICE_STANDS_AT_THE_SERVICE = "const done = arguments[arguments.length - 1];"
			+ " fetch('/api/v1/me').then((answer) => answer.json()).then((me) => done(me.notice), () => done(null))";

	private final MemberBrowser browser;

	NoticeAnswering(MemberBrowser browser) {
		this.browser = browser;
	}

	public void answer(String buttonLabel) {
		By button = By.xpath("//*[@data-testid='usage-notice']//button[normalize-space(.)='" + buttonLabel + "']");
		browser.awaitTheAccountShown();
		browser.driver().findElement(button).click();
		try {
			browser.awaitUntil(NOTICE_GONE);
			new WebDriverWait(browser.driver(), MemberBrowser.HANG_GUARD)
					.until(driver -> Boolean.FALSE.equals(((JavascriptExecutor) driver).executeAsyncScript(NOTICE_STANDS_AT_THE_SERVICE)));
		} catch (TimeoutException | ScriptTimeoutException theNoticeStaysOrTheAnswerDoesNotLand) {}
	}
}
