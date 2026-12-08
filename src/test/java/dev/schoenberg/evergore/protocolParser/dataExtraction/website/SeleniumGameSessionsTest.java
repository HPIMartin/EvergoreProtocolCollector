package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.WebDriver;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSessionFailed;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;
import dev.schoenberg.evergore.protocolParser.helper.config.CredentialsConfiguration;
import dev.schoenberg.evergore.protocolParser.helper.selenium.Driver;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.SERVER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.openqa.selenium.By.id;
import static org.openqa.selenium.By.xpath;

class SeleniumGameSessionsTest {
	private static final String USERNAME = "the-username";
	private static final String PASSWORD = "the-password";

	private final Configuration config = new Configuration();
	private final CredentialsConfiguration credentials = new CredentialsConfiguration(Optional.of(USERNAME), Optional.of(PASSWORD));
	private final LoggerSpy logger = new LoggerSpy();
	private final RecordingWebDriver webDriver = new RecordingWebDriver();
	private final MutableClock clock = new MutableClock();
	private final EvergoreSession evergoreSession = new EvergoreSession(clock, new CountingSleeper(clock));
	private BrowserStarts browsers;
	private SeleniumGameSessions tested;

	@BeforeEach
	void setup() {
		webDriver.navigateOnClick(xpath("//input[@type=\"submit\"]"), SERVER + "/portal");
		webDriver.navigateOnClick(xpath("//button[@type=\"submit\"]"), SERVER + "/" + config.server);
		browsers = new BrowserStarts(webDriver);
		tested = new SeleniumGameSessions(config, credentials, browsers, evergoreSession, logger);
	}

	@Test
	void signsInOnceWithTheConfiguredCredentials() {
		tested.open();

		assertThat(webDriver.keysSentTo(id("nameInput"))).containsExactly(USERNAME);
		assertThat(webDriver.keysSentTo(id("pwInput"))).containsExactly(PASSWORD);
	}

	@Test
	void opensOneBrowserAndLeavesItRunning() {
		tested.open();

		assertThat(browsers.started).isEqualTo(1);
		assertThat(webDriver.quitCalled()).isFalse();
	}

	@Test
	void answersASessionOfTheSignedInBrowserThatReadsPagesOfTheConfiguredServer() {
		webDriver.serve(SERVER + "/" + config.server + "?page=bank_guild", "Gildenkasse 5 Gold Gold");
		GameSession session = tested.open();

		String text = session.pageText("bank_guild");

		assertThat(text).isEqualTo("Gildenkasse 5 Gold Gold");
	}

	@Test
	void answersASessionThatIsUsableWhileItsBrowserAnswers() {
		GameSession session = tested.open();

		boolean usable = session.usable();

		assertThat(usable).isTrue();
	}

	@Test
	void failsWithTheReasonQuotedAndQuitsTheBrowserWhenTheSignInFails() {
		webDriver.failOnNavigate(new IllegalStateException("Login refused\nINFO forged line"));

		Throwable thrown = catchThrowable(tested::open);

		assertThat(thrown).isInstanceOf(GameSessionFailed.class).hasMessage("Evergore login failed: \"Login refused\\u000aINFO forged line\"").hasNoCause();
		assertThat(((GameSessionFailed) thrown).reason()).isEqualTo("\"Login refused\\u000aINFO forged line\"");
		assertThat(webDriver.quitCalled()).isTrue();
	}

	@Test
	void namesNeitherCredentialInTheFailure() {
		webDriver.stopNavigating();

		Throwable thrown = catchThrowable(tested::open);

		assertThat(thrown).isInstanceOf(GameSessionFailed.class);
		assertThat(thrown.getMessage()).doesNotContain(USERNAME, PASSWORD);
	}

	@Test
	void failsWhenTheBrowserCannotBeStarted() {
		browsers.failToStart(new IllegalStateException("no browser"));

		Throwable thrown = catchThrowable(tested::open);

		assertThat(thrown).isInstanceOf(GameSessionFailed.class).hasMessage("Evergore login failed: \"no browser\"");
	}

	@Test
	void sendsNoKeyAndFailsWhenTheUsernameIsAbsent() {
		tested = new SeleniumGameSessions(config, new CredentialsConfiguration(Optional.empty(), Optional.of(PASSWORD)), browsers, evergoreSession, logger);

		Throwable thrown = catchThrowable(tested::open);

		assertThat(thrown).isInstanceOf(GameSessionFailed.class);
		assertThat(webDriver.keysSentTo(id("nameInput"))).isEmpty();
		assertThat(webDriver.quitCalled()).isTrue();
	}

	@Test
	void sendsNoKeyAndFailsWhenThePasswordIsAbsent() {
		tested = new SeleniumGameSessions(config, new CredentialsConfiguration(Optional.of(USERNAME), Optional.empty()), browsers, evergoreSession, logger);

		Throwable thrown = catchThrowable(tested::open);

		assertThat(thrown).isInstanceOf(GameSessionFailed.class);
		assertThat(webDriver.keysSentTo(id("pwInput"))).isEmpty();
	}

	@Test
	void logsAFailedQuitAndStillFailsWithTheSignInFailure() {
		RuntimeException quitFailure = new RuntimeException("quit failed");
		webDriver.stopNavigating();
		webDriver.failOnQuit(quitFailure);

		Throwable thrown = catchThrowable(tested::open);

		assertThat(thrown).isInstanceOf(GameSessionFailed.class);
		assertThat(logger.errorMessages()).containsExactly("Failed to quit the WebDriver");
		assertThat(logger.errorThrowables()).containsExactly(quitFailure);
	}

	private static final class BrowserStarts extends Driver {
		private final WebDriver webDriver;
		private RuntimeException failure;
		private int started;

		private BrowserStarts(WebDriver webDriver) {
			super(null, null);
			this.webDriver = webDriver;
		}

		void failToStart(RuntimeException startFailure) {
			failure = startFailure;
		}

		@Override
		public WebDriver createWebDriver() {
			if (failure != null) {
				throw failure;
			}
			started++;
			return webDriver;
		}
	}
}
