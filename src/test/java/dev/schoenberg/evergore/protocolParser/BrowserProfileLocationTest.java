package dev.schoenberg.evergore.protocolParser;

import java.io.File;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.openqa.selenium.WebDriver;

import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;
import dev.schoenberg.evergore.protocolParser.helper.selenium.Browser;

import static java.util.Arrays.stream;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@ExtendWith(OrphanedBrowserSweep.class)
class BrowserProfileLocationTest {
	@Test
	void theProductionBrowserKeepsItsProfileUnderTheBuildDirectoryOfThisCheckout() {
		assumeTrue(browserIsOnPath(), "no firefox on the PATH: browser-driven check skipped");
		Configuration config = new Configuration();
		WebDriver driver = Browser.fromString(config.browser).getDriver(config);
		try {
			Path profile = FirefoxProfile.of(driver);

			assertThat(profile.toString()).startsWith(FirefoxProfile.browsersDirectoryOfThisCheckout() + File.separator);
		} finally {
			driver.quit();
		}
	}

	private static boolean browserIsOnPath() {
		String path = System.getenv("PATH");
		return path != null && stream(path.split(File.pathSeparator)).anyMatch(BrowserProfileLocationTest::containsABrowser);
	}

	private static boolean containsABrowser(String directory) {
		return new File(directory, "firefox").canExecute() || new File(directory, "firefox-esr").canExecute();
	}
}
