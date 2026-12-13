package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.TimeoutException;

import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.SERVER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class SeleniumGameSessionTest {
	private static final String PAGE = "stock_out_town&selection=0&pos=1";

	private final Configuration config = new Configuration();
	private final String pageUrl = SERVER + "/" + config.server + "?page=" + PAGE;
	private final String bankUrl = SERVER + "/" + config.server + "?page=bank_guild";
	private final RecordingWebDriver webDriver = new RecordingWebDriver();
	private final MutableClock clock = new MutableClock();
	private final SeleniumGameSession tested = new SeleniumGameSession(webDriver, new EvergoreSession(clock, new CountingSleeper(clock)), config.server);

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
		RecordedSignedOutPage signedOut = RecordedSignedOutPage.read();
		webDriver.redirect(bankUrl, signedOut.address());
		webDriver.serve(signedOut.address(), signedOut.text());

		boolean usable = tested.usable();

		assertThat(usable).isFalse();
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
}
