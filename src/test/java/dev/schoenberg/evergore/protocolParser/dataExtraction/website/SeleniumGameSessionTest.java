package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openqa.selenium.TimeoutException;

import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.SERVER;
import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class SeleniumGameSessionTest {
	private static final String PAGE = "stock_out_town&selection=0&pos=1";

	private final Configuration config = new Configuration();
	private final String pageUrl = SERVER + "/" + config.server + "?page=" + PAGE;
	private final String bankUrl = SERVER + "/" + config.server + "?page=bank_guild";
	private final RecordingWebDriver webDriver = new RecordingWebDriver();
	private final MutableClock clock = new MutableClock();
	private final CountingSleeper sleeper = new CountingSleeper(clock);
	private final SeleniumGameSession tested = new SeleniumGameSession(webDriver, new EvergoreSession(clock, sleeper), config.server);
	private Process browser;

	@AfterEach
	void endTheBrowser() {
		if (browser != null) {
			browser.destroyForcibly();
		}
	}

	@Test
	void givesTheTextOfThePageItOpens() {
		webDriver.serve(pageUrl, "Lager - Waren entnehmen");

		String text = tested.pageText(PAGE);

		assertThat(text).isEqualTo("Lager - Waren entnehmen");
	}

	@Test
	void opensThePageUnderTheGameOfItsServer() {
		tested.pageText(PAGE);

		assertThat(webDriver.navigatedUrls()).containsExactly(pageUrl);
	}

	@Test
	void failsWhenThePageNeverLoadsWithoutTouchingRealTime() {
		webDriver.neverLoad(pageUrl);

		Throwable thrown = catchThrowable(() -> tested.pageText(PAGE));

		assertThat(thrown).isInstanceOf(TimeoutException.class);
	}

	@Test
	void isUsableWhenTheGameAnswersItsGuildBankPageWithThatPage() {
		boolean usable = tested.usable();

		assertThat(usable).isTrue();
	}

	@Test
	void isNotUsableWhenTheGameAnswersItsGuildBankPageWithItsLoginPage() {
		webDriver.answerWithTheRecordedLoginPage(bankUrl);

		boolean usable = tested.usable();

		assertThat(usable).isFalse();
	}

	@Test
	void takesTheLoginPageForTheAnswerWithoutWaitingOutTheTimeout() {
		webDriver.answerWithTheRecordedLoginPage(bankUrl);

		tested.usable();

		assertThat(sleeper.callCount()).isZero();
	}

	@ParameterizedTest(name = "the made-up login address {0} is taken for the answer without waiting out the timeout")
	@ValueSource(strings = {"https://evergore.de/login?redirect=bank_guild", "https://evergore.de/login#x", "https://evergore.de/login/x"})
	void takesAMadeUpLoginAddressForTheAnswerWithoutWaitingOutTheTimeout(String madeUpLoginAddress) {
		webDriver.answerWithTheRecordedLoginPageAt(bankUrl, madeUpLoginAddress);

		boolean usable = tested.usable();

		assertThat(usable).isFalse();
		assertThat(sleeper.callCount()).isZero();
	}

	@ParameterizedTest(name = "the address {0} is no login page, so the answer is waited out and the session reads unusable")
	@ValueSource(strings = {"https://evergore.de/loginfoo", "https://example.org/login", "https://evergore.de/portal", "https://evergore.de/login.php"})
	void waitsOutTheTimeoutForAnAddressThatIsNoLoginPageOfTheGame(String address) {
		webDriver.redirect(bankUrl, address);

		boolean usable = tested.usable();

		assertThat(usable).isFalse();
		assertThat(clock.instant()).isAfterOrEqualTo(Instant.EPOCH.plus(Duration.ofMinutes(1)));
	}

	@Test
	void asksTheGameForItsGuildBankPageToTellASignedInSessionFromASignedOutOne() {
		webDriver.serve(bankUrl, "Gildenkasse");

		tested.usable();

		assertThat(webDriver.navigatedUrls()).containsExactly(bankUrl);
	}

	@Test
	void isNotUsableOnceItsBrowserCannotAnswer() {
		webDriver.failOnCurrentUrl(new IllegalStateException("the browser is gone"));

		boolean usable = tested.usable();

		assertThat(usable).isFalse();
	}

	@Test
	void quitsItsBrowserWhenClosed() {
		tested.close();

		assertThat(webDriver.quitCalled()).isTrue();
	}

	@Test
	void failsToCloseWhileItsBrowserStillRuns() throws IOException {
		startABrowser();

		Throwable thrown = catchThrowable(tested::close);

		assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("The browser still runs after its session was quit");
	}

	@Test
	void closesWithoutAFailureOnceItsBrowserHasEnded() throws IOException {
		startABrowser();
		webDriver.onQuit(() -> silentThrow(() -> browser.destroyForcibly().waitFor()));

		Throwable thrown = catchThrowable(tested::close);

		assertThat(thrown).isNull();
	}

	private void startABrowser() throws IOException {
		browser = new ProcessBuilder("cat").start();
		webDriver.runAs(browser.toHandle());
	}
}
