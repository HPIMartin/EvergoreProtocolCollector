package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import org.junit.jupiter.api.Test;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.SERVER;
import static org.assertj.core.api.Assertions.assertThat;

class RecordedSignedOutPageTest {
	@Test
	void givesTheAddressTheBrowserLandedOn() {
		RecordedSignedOutPage tested = RecordedSignedOutPage.read();

		String address = tested.address();

		assertThat(address).isEqualTo(SERVER + "/login");
	}

	@Test
	void givesTheBodyTextWithoutTheAddressAndTheBlankLineAfterIt() {
		RecordedSignedOutPage tested = RecordedSignedOutPage.read();

		String text = tested.text();

		assertThat(text).startsWith("Konto\nAnmelden");
	}
}
