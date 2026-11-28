package dev.schoenberg.evergore.protocolParser.acceptance.browser;

import java.io.File;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.openqa.selenium.WebDriver;

import dev.schoenberg.evergore.protocolParser.FirefoxProfile;
import dev.schoenberg.evergore.protocolParser.OrphanedBrowserSweep;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@ExtendWith(OrphanedBrowserSweep.class)
class BrowserChoiceProfileLocationTest {
	@Test
	void theAcceptanceBrowserKeepsItsProfileUnderTheBuildDirectoryOfThisCheckout() {
		assumeTrue(System.getProperty("acceptance.grid") == null, "the grid runs the browser elsewhere: local profile check skipped");
		BrowserChoice tested = new BrowserChoice();
		WebDriver driver = tested.start();
		try {
			Path profile = FirefoxProfile.of(driver);

			assertThat(profile.toString()).startsWith(FirefoxProfile.browsersDirectoryOfThisCheckout() + File.separator);
		} finally {
			driver.quit();
		}
	}
}
