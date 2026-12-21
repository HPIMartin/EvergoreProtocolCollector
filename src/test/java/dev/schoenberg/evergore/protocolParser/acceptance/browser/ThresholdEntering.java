package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;

import static org.assertj.core.api.Assertions.assertThat;

public final class ThresholdEntering {
	private static final String KEPT = "document.querySelector(\"button[aria-label='\" + arguments[0] + \" speichern']\").closest('tr').getAttribute('aria-busy') !== 'true'";

	private final MemberBrowser browser;

	ThresholdEntering(MemberBrowser browser) {
		this.browser = browser;
	}

	public void save(String item, Optional<Integer> quality, Optional<String> variant, String entry) {
		String label = labelOf(item, quality, variant);
		WebElement field = fieldOf(label);
		field.clear();
		if (!entry.isEmpty()) {
			field.sendKeys(entry);
		}
		browser.driver().findElement(By.cssSelector("button[aria-label='" + label + " speichern']")).click();
		browser.awaitUntil(KEPT, label);
	}

	public void keep(String item, Optional<Integer> quality, Optional<String> variant, String entry) {
		save(item, quality, variant, entry);

		String label = labelOf(item, quality, variant);
		WebElement row = browser.driver().findElement(By.cssSelector("button[aria-label='" + label + " speichern']")).findElement(By.xpath("ancestor::tr"));
		assertThat(row.findElements(By.cssSelector("[data-testid=status-panel]"))).as("the status panels of the row of %s after its save", label).isEmpty();
		assertThat(fieldOf(label).getDomProperty("value")).as("the threshold the row of %s holds after its save", label).isEqualTo(grouped(entry));
	}

	private WebElement fieldOf(String label) {
		return browser.driver().findElement(By.cssSelector("input[aria-label='Schwelle von " + label + "']"));
	}

	private static String labelOf(String item, Optional<Integer> quality, Optional<String> variant) {
		return Stream.of(Optional.of(item), quality.map(String::valueOf), variant).flatMap(Optional::stream).reduce((first, second) -> first + " " + second).orElseThrow();
	}

	private static String grouped(String entry) {
		return entry.isEmpty() ? "" : String.format(Locale.GERMANY, "%,d", Long.parseLong(entry.replace(".", "")));
	}
}
