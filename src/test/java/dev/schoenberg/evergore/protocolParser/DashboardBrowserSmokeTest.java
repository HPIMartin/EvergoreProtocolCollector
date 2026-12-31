package dev.schoenberg.evergore.protocolParser;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.List;

import jakarta.inject.Inject;

import io.micronaut.context.annotation.Property;
import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.scheduling.DefaultTaskExceptionHandler;
import io.micronaut.test.annotation.MockBean;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.openqa.selenium.By;
import org.openqa.selenium.Cookie;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.WebDriverWait;

import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;
import dev.schoenberg.evergore.protocolParser.helper.selenium.Browser;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static java.util.Arrays.stream;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@MicronautTest
@Property(name = "evergore.collector.initial-delay", value = "0s")
@ExtendWith(OrphanedBrowserSweep.class)
class DashboardBrowserSmokeTest {
	private static final Path WORKING_DB = Paths.get("build/tmp/dashboardBrowser/dashboardBrowser.sqlite");
	private static final Duration RENDER_GUARD = Duration.ofSeconds(30);
	private static final By ACTIVE_ROW = By.cssSelector("[data-testid='active-roster'] [data-testid='data-row']");
	private static final By DORMANT_ROW = By.cssSelector("[data-testid='dormant-roster'] [data-testid='data-row']");
	private static final By DATA_ROW = By.cssSelector("[data-testid='data-row']");
	private static final By TOTAL_ROW = By.cssSelector("[data-testid='total-row']");
	private static final By STAT_HEADER = By.cssSelector("[data-testid='stat-header']");

	static {
		silentThrow(() -> {
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			try (InputStream src = DashboardBrowserSmokeTest.class.getResourceAsStream("/testdata.sqlite")) {
				Files.copy(src, WORKING_DB);
			}
		});
	}

	private @Inject EmbeddedServer server;
	private @Inject BootSignalRecorder signals;
	private @Inject Configuration config;

	@BeforeEach
	void setup() {
		assumeTrue(browserIsOnPath(), "no firefox on the PATH: browser-driven check skipped");
		signals.awaitCollection();
	}

	@Test
	void theOverviewShowsEveryAvatarActiveInTheWindowWithItsRecomputedBankTotals() {
		List<List<String>> rows = renderedRowsOf("/overview", ACTIVE_ROW);

		assertThat(rows)
				.containsExactly(List.of("Boreas", "750", "0", "77", "0", "827", "0", "05.02.2024 09:00", "01.02.2024 09:00"),
						List.of("Brynja", "0", "0", "1.217", "0", "1.217", "0", "06.02.2024 10:00", "–"),
						List.of("Calix", "0", "300", "0", "0", "-300", "0", "–", "01.03.2024 08:00"));
	}

	@Test
	void theOverviewShowsTheAvatarWhoseLastMoveTrailsTheNewestByMoreThanTheWindowAsDormant() {
		List<List<String>> rows = renderedRowsOf("/overview", DORMANT_ROW);

		assertThat(rows).containsExactly(List.of("Aurora", "1.500", "200", "308", "300", "1.308", "0", "17.01.2024 12:00", "12.01.2024 12:00"));
	}

	@Test
	void theOverviewOpensWithTheGuildsPositionStatedInFourFigures() {
		List<String> position = renderedPositionOf("/overview");

		assertThat(position).containsExactly("1.750", "1.182", "120", "240");
	}

	@Test
	void theOverviewNamesEveryFigureOfTheGuildsPositionInTheStylesheetsOwnCasing() {
		List<String> labels = renderedPositionLabelsOf("/overview");

		assertThat(labels).containsExactly("GILDENBANK", "GILDENLAGERWERT", "GILDENSPENDE", "HANDWERKSSUBVENTIONEN");
	}

	@Test
	void theSwitchChangesTheSixthColumnInTheBundleTheJarShips() {
		List<String> headersAfterSwitching = headersAfterPickingTheFigureBeforeDeductions("/overview");

		assertThat(headersAfterSwitching).element(5).isEqualTo("Vor Abzügen");
	}

	@Test
	void theOverviewStatesTheGuildWideTotalRowOnceAcrossBothTables() {
		List<List<String>> totals = renderedRowsOf("/overview", TOTAL_ROW);

		assertThat(totals).containsExactly(List.of("Gilde", "2.250", "500", "1.602", "300", "3.052", "0", "–", "–"));
	}

	@Test
	void aBankDeepLinkShowsThatAvatarsEntriesNewestFirst() {
		List<List<String>> rows = renderedRowsOf("/avatars/Aurora/bank");

		assertThat(rows)
				.containsExactly(List.of("12.01.2024 12:00", "Aurora", "200", "Entnahme"), List.of("11.01.2024 11:00", "Aurora", "500", "Einzahlung"),
						List.of("10.01.2024 10:00", "Aurora", "1.000", "Einzahlung"));
	}

	private List<String> renderedPositionLabelsOf(String clientRoute) {
		return textsInTheStatHeader(clientRoute, "dt");
	}

	private List<String> renderedPositionOf(String clientRoute) {
		return textsInTheStatHeader(clientRoute, "dd");
	}

	private List<String> textsInTheStatHeader(String clientRoute, String element) {
		WebDriver driver = Browser.fromString(config.browser).getDriver(config);
		try {
			openAndAwaitTheStatHeader(driver, clientRoute);

			return driver.findElement(STAT_HEADER).findElements(By.cssSelector(element)).stream().map(WebElement::getText).toList();
		} finally {
			driver.quit();
		}
	}

	private List<String> headersAfterPickingTheFigureBeforeDeductions(String clientRoute) {
		WebDriver driver = Browser.fromString(config.browser).getDriver(config);
		try {
			openAndAwaitTheStatHeader(driver, clientRoute);
			driver.findElements(By.cssSelector("[data-testid='switch-figure'] input")).get(1).click();
			new WebDriverWait(driver, RENDER_GUARD).until(browser -> renderedColumnLabels(browser).contains("Vor Abzügen"));

			return renderedColumnLabels(driver);
		} finally {
			driver.quit();
		}
	}

	private static List<String> renderedColumnLabels(WebDriver driver) {
		return driver.findElements(By.cssSelector("[data-testid='active-roster'] [data-testid='column-label']")).stream().map(WebElement::getText).toList();
	}

	private void openLoggedIn(WebDriver driver, String clientRoute) {
		String origin = "http://localhost:" + server.getPort();
		driver.get(origin + "/login");
		driver.manage().addCookie(new Cookie(LoginCookie.NAME, LoginCookie.valueFor(server)));
		driver.get(origin + clientRoute);
	}

	private void openAndAwaitTheStatHeader(WebDriver driver, String clientRoute) {
		openLoggedIn(driver, clientRoute);
		new WebDriverWait(driver, RENDER_GUARD).until(browser -> !browser.findElements(STAT_HEADER).isEmpty());
	}

	private List<List<String>> renderedRowsOf(String clientRoute) {
		return renderedRowsOf(clientRoute, DATA_ROW);
	}

	private List<List<String>> renderedRowsOf(String clientRoute, By rowSelector) {
		WebDriver driver = Browser.fromString(config.browser).getDriver(config);
		try {
			openLoggedIn(driver, clientRoute);
			new WebDriverWait(driver, RENDER_GUARD).until(browser -> !browser.findElements(rowSelector).isEmpty());

			return driver.findElements(rowSelector).stream().map(DashboardBrowserSmokeTest::cellsOf).toList();
		} finally {
			driver.quit();
		}
	}

	private static List<String> cellsOf(WebElement row) {
		return row.findElements(By.cssSelector("th, td")).stream().map(WebElement::getText).toList();
	}

	private static boolean browserIsOnPath() {
		String path = System.getenv("PATH");
		if (path == null) {
			return false;
		}
		return stream(path.split(File.pathSeparator)).anyMatch(DashboardBrowserSmokeTest::containsABrowser);
	}

	private static boolean containsABrowser(String directory) {
		return new File(directory, "firefox").canExecute() || new File(directory, "firefox-esr").canExecute();
	}

	@MockBean(Configuration.class)
	Configuration configurationMock() {
		return new TestConfiguration();
	}

	public static class TestConfiguration extends Configuration {
		@Override
		public String getDatabasePath() {
			return WORKING_DB.toString();
		}
	}

	@MockBean(EvergoreDataExtractor.class)
	TestEvergoreDataExtractor testEvergoreDataExtractor() {
		return new TestEvergoreDataExtractor();
	}

	public static class TestEvergoreDataExtractor extends EvergoreDataExtractor {
		public TestEvergoreDataExtractor() {
			super(null, null, null, null, null, null, null);
		}

		@Override
		public MovementsAdded loadData() {
			return new MovementsAdded(0, 0);
		}
	}

	@MockBean(PreDatabaseConnectionHook.class)
	PreDatabaseConnectionHook databaseHook() {
		return () -> {};
	}

	@MockBean(PostCollectionHook.class)
	PostCollectionHook collectionHook(BootSignalRecorder recorder) {
		return recorder::recordCollectionFinished;
	}

	@MockBean(DefaultTaskExceptionHandler.class)
	DefaultTaskExceptionHandler exceptionHandler(BootSignalRecorder recorder) {
		return new TestTaskExceptionHandler(recorder);
	}

	public static class TestTaskExceptionHandler extends DefaultTaskExceptionHandler {
		private final BootSignalRecorder signals;

		public TestTaskExceptionHandler(BootSignalRecorder signals) {
			this.signals = signals;
		}

		@Override
		public void handle(Object bean, Throwable throwable) {
			signals.recordException();
		}
	}
}
