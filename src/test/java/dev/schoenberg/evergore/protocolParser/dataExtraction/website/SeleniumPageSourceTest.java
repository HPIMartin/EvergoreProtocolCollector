package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PageContents;
import dev.schoenberg.evergore.protocolParser.dataExtraction.RecordingGameSession;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.SERVER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class SeleniumPageSourceTest {
	private static final Optional<GameSession> NONE = Optional.empty();

	private final LoggerSpy logger = new LoggerSpy();
	private final RecordingGameSession handedSession = new RecordingGameSession();
	private SeleniumPageSource tested;

	@BeforeEach
	void setup() {
		tested = new SeleniumPageSource(new Configuration(), logger);
	}

	@Test
	void readsBothProtocolsThroughTheHandedSession() {
		PageContents contents = tested.load(Optional.of(handedSession));

		assertThat(contents).isNotNull();
		assertThat(handedSession.pagesAsked()).containsExactly("guild_protocol&selection=2&pos=1", "town_protocol&selection=3&pos=1");
	}

	@Test
	void leavesTheHandedSessionOpen() {
		tested.load(Optional.of(handedSession));

		assertThat(handedSession.closed()).isZero();
	}

	@Test
	void leavesTheHandedSessionOpenWhenAPageDoesNotLoad() {
		handedSession.failingToRead(new IllegalStateException("page did not load"));

		catchThrowable(() -> tested.load(Optional.of(handedSession)));

		assertThat(handedSession.closed()).isZero();
	}

	@Test
	void propagatesTheFailureOfAPage() {
		IllegalStateException failure = new IllegalStateException("page did not load");
		handedSession.failingToRead(failure);

		Throwable thrown = catchThrowable(() -> tested.load(Optional.of(handedSession)));

		assertThat(thrown).isSameAs(failure);
	}

	@Test
	void logsTheFailureOfAPage() {
		handedSession.failingToRead(new IllegalStateException("page did not load"));

		catchThrowable(() -> tested.load(Optional.of(handedSession)));

		assertThat(logger.errorMessages()).containsExactly("Failed to scrape Evergore");
	}

	@Test
	void failsAndReadsNoPageWhenNoSessionIsHandedIn() {
		Throwable thrown = catchThrowable(() -> tested.load(NONE));

		assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("No game session, so the scrape reaches no protocol entries");
		assertThat(logger.errorMessages()).containsExactly("Failed to scrape Evergore");
		assertThat(logger.errorThrowables()).containsExactly(thrown);
	}

	@Test
	void failsAndReadsNoPageWhenTheHandedSessionIsUnusable() {
		handedSession.unusable();

		Throwable thrown = catchThrowable(() -> tested.load(Optional.of(handedSession)));

		assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("No game session, so the scrape reaches no protocol entries");
		assertThat(handedSession.pagesAsked()).isEmpty();
		assertThat(handedSession.closed()).isZero();
	}

	@Test
	void failsAndReadsNoProtocolPageWhenTheGameAnswersTheHandedSessionWithItsLoginPage() {
		Configuration config = new Configuration();
		RecordingWebDriver webDriver = new RecordingWebDriver();
		String bankUrl = SERVER + "/" + config.server + "?page=bank_guild";
		webDriver.answerWithTheRecordedLoginPage(bankUrl);
		MutableClock clock = new MutableClock();
		GameSession signedOutSession = new SeleniumGameSession(webDriver, new EvergoreSession(clock, new CountingSleeper(clock)), config.server);

		Throwable thrown = catchThrowable(() -> tested.load(Optional.of(signedOutSession)));

		assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("No game session, so the scrape reaches no protocol entries");
		assertThat(webDriver.navigatedUrls()).containsExactly(bankUrl);
		assertThat(webDriver.quitCalled()).isFalse();
	}
}
