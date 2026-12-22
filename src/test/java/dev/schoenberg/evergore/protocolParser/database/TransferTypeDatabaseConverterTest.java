package dev.schoenberg.evergore.protocolParser.database;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class TransferTypeDatabaseConverterTest {
	private final TransferTypeDatabaseConverter tested = new TransferTypeDatabaseConverter();

	@Test
	void writesAnUnknownStoredStringQuotedAndEscapedIntoTheMessage() {
		Throwable failure = catchThrowable(() -> tested.convert("Einlagerung\nINFO forged line"));

		assertThat(failure).hasMessage("Unknown TransferType: \"Einlagerung\\u000aINFO forged line\"");
	}
}
