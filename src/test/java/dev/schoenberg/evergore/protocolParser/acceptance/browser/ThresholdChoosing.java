package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.util.List;
import java.util.Optional;

import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;

import static org.assertj.core.api.Assertions.assertThat;

public final class ThresholdChoosing {
	private static final String CLEARED_TIMINGS = "performance.clearResourceTimings()";
	private static final String ANSWERED_CHOICE = "performance.getEntriesByType('resource').some(entry => entry.name.endsWith('/api/v1/thresholds/shown'))";
	private static final String KEPT = ANSWERED_CHOICE
			+ " && document.querySelector(\"input[aria-label='Zeigen von \" + arguments[0] + \"']\").getAttribute('aria-disabled') !== 'true'";

	private final MemberBrowser browser;

	ThresholdChoosing(MemberBrowser browser) {
		this.browser = browser;
	}

	public void tickTo(String item, Optional<Integer> quality, Optional<String> variant, boolean shown) {
		String label = ThresholdEntering.labelOf(item, quality, variant);
		if (tickOf(label).isSelected() == shown) {
			choose(label, !shown);
		}
		choose(label, shown);
	}

	private void choose(String label, boolean wanted) {
		browser.execute(CLEARED_TIMINGS);
		tickOf(label).click();
		browser.awaitUntil(KEPT, label);

		WebElement row = tickOf(label).findElement(By.xpath("ancestor::tr"));
		List<WebElement> statusPanels = row.findElements(By.cssSelector("[data-testid=status-panel]"));
		boolean ticked = tickOf(label).isSelected();
		assertThat(statusPanels).as("the status panels of the row of %s after its choice", label).isEmpty();
		assertThat(ticked).as("the tick the row of %s holds after its choice", label).isEqualTo(wanted);
	}

	private WebElement tickOf(String label) {
		return browser.driver().findElement(By.cssSelector("input[aria-label='Zeigen von " + label + "']"));
	}
}
