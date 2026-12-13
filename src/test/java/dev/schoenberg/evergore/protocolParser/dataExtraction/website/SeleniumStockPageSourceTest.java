package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.RecordedStockPages;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPages;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPart;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockReadFailure;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;
import dev.schoenberg.evergore.protocolParser.helper.config.CredentialsConfiguration;
import dev.schoenberg.evergore.protocolParser.helper.selenium.Driver;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.SERVER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.openqa.selenium.By.id;
import static org.openqa.selenium.By.xpath;

class SeleniumStockPageSourceTest {
	private static final String USERNAME = "the-username";
	private static final String PASSWORD = "the-password";
	private static final String TOWN = "stock_out_town&selection=0&pos=";
	private static final String GUILD = "stock_out_guild&selection=0&pos=";
	private static final String BANK = "bank_guild";
	private static final By CONSENT_BANNER = xpath("//button[@class=\"fc-button fc-cta-consent fc-primary-button\" and p[@class=\"fc-button-label\" and text()=\"Einwilligen\"]]");
	private static final By LOGIN_SUBMIT = xpath("//input[@type=\"submit\"]");
	private static final By PORTAL_SUBMIT = xpath("//button[@type=\"submit\"]");
	private static final Optional<GameSession> NONE = Optional.empty();

	private final Configuration config = new Configuration();
	private final CredentialsConfiguration credentials = new CredentialsConfiguration(Optional.of(USERNAME), Optional.of(PASSWORD));
	private final LoggerSpy logger = new LoggerSpy();
	private final RecordingWebDriver ownDriver = new RecordingWebDriver();
	private final RecordingWebDriver handedDriver = new RecordingWebDriver();
	private final MutableClock clock = new MutableClock();
	private final CountingSleeper sleeper = new CountingSleeper(clock);
	private final EvergoreSession evergoreSession = new EvergoreSession(clock, sleeper);
	private CountingDriver browsers;
	private SeleniumStockPageSource tested;

	@BeforeEach
	void setup() {
		ownDriver.navigateOnClick(LOGIN_SUBMIT, SERVER + "/portal");
		ownDriver.navigateOnClick(PORTAL_SUBMIT, SERVER + "/" + config.server);
		serveTheRecordedStock(ownDriver);
		serveTheRecordedStock(handedDriver);
		browsers = new CountingDriver(ownDriver);
		tested = sourceFor(credentials);
	}

	private SeleniumStockPageSource sourceFor(CredentialsConfiguration signInCredentials) {
		return new SeleniumStockPageSource(new SeleniumGameSessions(config, signInCredentials, browsers, evergoreSession, logger), logger);
	}

	@Test
	void signsInOnceWithTheConfiguredCredentialsWhenNoSessionIsHandedIn() {
		tested.load(NONE);

		assertThat(ownDriver.keysSentTo(id("nameInput"))).containsExactly(USERNAME);
		assertThat(ownDriver.keysSentTo(id("pwInput"))).containsExactly(PASSWORD);
	}

	@Test
	void asksTheStockPagesOneByOneAndNoOtherPage() {
		tested.load(NONE);

		assertThat(ownDriver.navigatedUrls()).containsExactlyElementsOf(withTheLogin(theRecordedPageUrls()));
	}

	@Test
	void returnsTheRecordedPagesOfEachStorageAndOfTheGuildBank() {
		StockPages pages = tested.load(NONE);

		assertThat(pages).isEqualTo(new StockPages(RecordedStockPages.town(), RecordedStockPages.guild(), RecordedStockPages.bank()));
	}

	@Test
	void clicksNothingBeyondTheButtonsOfTheSignIn() {
		tested.load(NONE);

		assertThat(ownDriver.clickOrder()).containsExactly(CONSENT_BANNER, LOGIN_SUBMIT, PORTAL_SUBMIT);
	}

	@ParameterizedTest(name = "a total of {0} rows asks {1} pages of each storage")
	@CsvSource({"0, 1", "1, 1", "20, 1", "21, 2", "40, 2", "41, 3", "460, 23"})
	void asksAsManyPagesOfAStorageAsItsTotalNeedsAtTwentyRowsAPage(int total, int pages) {
		ownDriver.serve(pageUrl(TOWN + 1), pagedText(total));
		ownDriver.serve(pageUrl(GUILD + 1), pagedText(total));

		tested.load(NONE);

		assertThat(ownDriver.navigatedUrls()).containsExactlyElementsOf(withTheLogin(pageUrls(pages, pages)));
	}

	@Test
	void quitsTheBrowserItOpened() {
		tested.load(NONE);

		assertThat(ownDriver.quitCalled()).isTrue();
	}

	@Test
	void quitsTheBrowserItOpenedWhenAPageDoesNotLoad() {
		ownDriver.neverLoad(pageUrl(GUILD + 2));

		catchThrowable(() -> tested.load(NONE));

		assertThat(ownDriver.quitCalled()).isTrue();
	}

	@Test
	void logsAQuitFailureWithoutDiscardingThePages() {
		ownDriver.failOnQuit(new IllegalStateException("quit failed"));

		StockPages pages = tested.load(NONE);

		assertThat(pages.guildBank()).isEqualTo(RecordedStockPages.bank());
		assertThat(logger.errorMessages()).containsExactly("Failed to quit the WebDriver");
	}

	@ParameterizedTest(name = "the page {0} that does not load fails the {1}")
	@CsvSource({"stock_out_town&selection=0&pos=1, STADTLAGER", "stock_out_town&selection=0&pos=5, STADTLAGER", "stock_out_guild&selection=0&pos=1, GILDENLAGER",
			"stock_out_guild&selection=0&pos=2, GILDENLAGER", "bank_guild, GILDENKASSE"})
	void failsNamingThePartOfAPageThatDoesNotLoad(String page, StockPart part) {
		ownDriver.neverLoad(pageUrl(page));

		Throwable thrown = catchThrowable(() -> tested.load(NONE));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", part).hasFieldOrPropertyWithValue("row", Optional.empty());
	}

	@Test
	void asksNoPageAfterOneThatDoesNotLoad() {
		String failing = pageUrl(TOWN + 5);
		ownDriver.neverLoad(failing);

		catchThrowable(() -> tested.load(NONE));

		assertThat(ownDriver.navigatedUrls()).hasSize(6).last().isEqualTo(failing);
	}

	@Test
	void warnsWithTheReasonQuotedWhenAPageDoesNotLoad() {
		ownDriver.neverLoad(pageUrl(BANK));

		catchThrowable(() -> tested.load(NONE));

		assertThat(logger.warnMessages()).singleElement().asString().startsWith("Evergore stock page did not load: \"").endsWith("\"").doesNotContain("\n");
	}

	@ParameterizedTest(name = "a first page of the {1} without its total fails the {1}")
	@CsvSource({"stock_out_town&selection=0&pos=1, STADTLAGER", "stock_out_guild&selection=0&pos=1, GILDENLAGER"})
	void failsNamingTheStorageWhoseFirstPageNamesNoTotal(String page, StockPart part) {
		ownDriver.serve(pageUrl(page), "Kyllburg\n1098 Gold\nHilfe & Informationen");

		Throwable thrown = catchThrowable(() -> tested.load(NONE));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", part).hasFieldOrPropertyWithValue("row", Optional.empty());
	}

	@Test
	void failsTheWholeStockWhenTheSignInFails() {
		ownDriver.stopNavigating();

		Throwable thrown = catchThrowable(() -> tested.load(NONE));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", StockPart.STOCK).hasFieldOrPropertyWithValue("row", Optional.empty());
	}

	@Test
	void opensNoPageWhenTheSignInFails() {
		ownDriver.stopNavigating();

		catchThrowable(() -> tested.load(NONE));

		assertThat(ownDriver.navigatedUrls()).containsExactly(SERVER + "/login");
	}

	@Test
	void quitsTheBrowserItOpenedWhenTheSignInFails() {
		ownDriver.stopNavigating();

		catchThrowable(() -> tested.load(NONE));

		assertThat(ownDriver.quitCalled()).isTrue();
	}

	@Test
	void warnsWithTheReasonQuotedAndNoCredentialWhenTheSignInFails() {
		ownDriver.stopNavigating();

		catchThrowable(() -> tested.load(NONE));

		assertThat(logger.warnMessages())
				.singleElement()
				.asString()
				.startsWith("Evergore login failed, so the stock reading reaches no page: \"")
				.endsWith("\"")
				.doesNotContain("\n", USERNAME, PASSWORD);
	}

	@Test
	void failsTheWholeStockWhenTheBrowserCannotBeStarted() {
		browsers.failToStart(new IllegalStateException("no browser"));

		Throwable thrown = catchThrowable(() -> tested.load(NONE));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", StockPart.STOCK);
	}

	@Test
	void sendsNoKeysAndFailsTheWholeStockWhenTheUsernameIsAbsent() {
		tested = sourceFor(new CredentialsConfiguration(Optional.empty(), Optional.of(PASSWORD)));

		Throwable thrown = catchThrowable(() -> tested.load(NONE));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", StockPart.STOCK);
		assertThat(ownDriver.keysSentTo(id("nameInput"))).isEmpty();
	}

	@Test
	void readsTheRecordedPagesThroughAHandedSession() {
		GameSession handed = handedSession();

		StockPages pages = tested.load(Optional.of(handed));

		assertThat(pages).isEqualTo(new StockPages(RecordedStockPages.town(), RecordedStockPages.guild(), RecordedStockPages.bank()));
	}

	@Test
	void opensNoBrowserAndSignsInNowhereWhenASessionIsHandedIn() {
		GameSession handed = handedSession();

		tested.load(Optional.of(handed));

		assertThat(browsers.created()).isZero();
		assertThat(handedDriver.keysSentTo(id("nameInput"))).isEmpty();
		assertThat(handedDriver.clickOrder()).isEmpty();
		assertThat(handedDriver.navigatedUrls()).containsExactlyElementsOf(withTheProbe(theRecordedPageUrls()));
	}

	@Test
	void leavesAHandedSessionOpen() {
		GameSession handed = handedSession();

		tested.load(Optional.of(handed));

		assertThat(handedDriver.quitCalled()).isFalse();
	}

	@Test
	void leavesAHandedSessionOpenWhenAPageDoesNotLoad() {
		handedDriver.neverLoad(pageUrl(TOWN + 2));
		GameSession handed = handedSession();

		catchThrowable(() -> tested.load(Optional.of(handed)));

		assertThat(handedDriver.quitCalled()).isFalse();
	}

	@Test
	void signsInOnItsOwnWhenTheHandedSessionIsUnusable() {
		handedDriver.failOnCurrentUrl(new IllegalStateException("the browser is gone"));
		GameSession handed = handedSession();

		StockPages pages = tested.load(Optional.of(handed));

		assertThat(pages).isEqualTo(new StockPages(RecordedStockPages.town(), RecordedStockPages.guild(), RecordedStockPages.bank()));
		assertThat(ownDriver.keysSentTo(id("nameInput"))).containsExactly(USERNAME);
		assertThat(handedDriver.navigatedUrls()).containsExactly(pageUrl(BANK));
	}

	@Test
	void signsInOnItsOwnWhenTheGameAnswersTheHandedSessionWithItsLoginPage() {
		handedDriver.answerWithTheRecordedLoginPage(pageUrl(BANK));
		GameSession handed = handedSession();

		StockPages pages = tested.load(Optional.of(handed));

		assertThat(pages).isEqualTo(new StockPages(RecordedStockPages.town(), RecordedStockPages.guild(), RecordedStockPages.bank()));
		assertThat(ownDriver.keysSentTo(id("nameInput"))).containsExactly(USERNAME);
		assertThat(handedDriver.navigatedUrls()).containsExactly(pageUrl(BANK));
		assertThat(handedDriver.quitCalled()).isFalse();
	}

	@Test
	void quitsOnlyTheBrowserItOpenedWhenTheHandedSessionIsUnusable() {
		handedDriver.failOnCurrentUrl(new IllegalStateException("the browser is gone"));
		GameSession handed = handedSession();

		tested.load(Optional.of(handed));

		assertThat(ownDriver.quitCalled()).isTrue();
		assertThat(handedDriver.quitCalled()).isFalse();
	}

	private GameSession handedSession() {
		return new SeleniumGameSession(handedDriver, evergoreSession, config.server);
	}

	@ParameterizedTest(name = "a first page of the {1} with a total beyond the bound of a read fails the {1} before its other pages are asked")
	@CsvSource({"stock_out_town&selection=0&pos=1, STADTLAGER", "stock_out_guild&selection=0&pos=1, GILDENLAGER"})
	void failsNamingTheStorageWhoseFirstPageNamesATotalBeyondTheBoundOfARead(String page, StockPart part) {
		ownDriver.serve(pageUrl(page), pagedText(999_999_999));

		Throwable thrown = catchThrowable(() -> tested.load(NONE));

		assertThat(thrown).isInstanceOf(StockReadFailure.class).hasFieldOrPropertyWithValue("part", part).hasFieldOrPropertyWithValue("row", Optional.empty());
		assertThat(ownDriver.navigatedUrls()).last().isEqualTo(pageUrl(page));
	}

	private String pageUrl(String page) {
		return SERVER + "/" + config.server + "?page=" + page;
	}

	private List<String> theRecordedPageUrls() {
		return pageUrls(RecordedStockPages.town().size(), RecordedStockPages.guild().size());
	}

	private List<String> pageUrls(int townPages, int guildPages) {
		List<String> urls = new ArrayList<>();
		IntStream.rangeClosed(1, townPages).forEach(position -> urls.add(pageUrl(TOWN + position)));
		IntStream.rangeClosed(1, guildPages).forEach(position -> urls.add(pageUrl(GUILD + position)));
		urls.add(pageUrl(BANK));
		return urls;
	}

	private static List<String> withTheLogin(List<String> pageUrls) {
		List<String> urls = new ArrayList<>();
		urls.add(SERVER + "/login");
		urls.addAll(pageUrls);
		return urls;
	}

	private List<String> withTheProbe(List<String> pageUrls) {
		List<String> urls = new ArrayList<>();
		urls.add(pageUrl(BANK));
		urls.addAll(pageUrls);
		return urls;
	}

	private static String pagedText(int total) {
		return "Kyllburg\n1098 Gold\n\n<< 1 bis 20 >>   (Gesamt: " + total + ")\n\nHilfe & Informationen";
	}

	private void serveTheRecordedStock(RecordingWebDriver driver) {
		List<String> town = RecordedStockPages.town();
		List<String> guild = RecordedStockPages.guild();
		IntStream.range(0, town.size()).forEach(index -> driver.serve(pageUrl(TOWN + (index + 1)), town.get(index)));
		IntStream.range(0, guild.size()).forEach(index -> driver.serve(pageUrl(GUILD + (index + 1)), guild.get(index)));
		driver.serve(pageUrl(BANK), RecordedStockPages.bank());
	}

	private static final class CountingDriver extends Driver {
		private final WebDriver webDriver;
		private RuntimeException failure;
		private int created;

		private CountingDriver(WebDriver webDriver) {
			super(null, null);
			this.webDriver = webDriver;
		}

		void failToStart(RuntimeException startFailure) {
			failure = startFailure;
		}

		int created() {
			return created;
		}

		@Override
		public WebDriver createWebDriver() {
			created++;
			if (failure != null) {
				throw failure;
			}
			return webDriver;
		}
	}
}
