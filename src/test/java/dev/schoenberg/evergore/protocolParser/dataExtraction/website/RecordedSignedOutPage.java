package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

record RecordedSignedOutPage(String address, String text) {
	private static final String RECORDED = "/gameSignedOut/2026-12-11/page-bank-guild.txt";
	private static final String BLANK_LINE_AFTER_THE_ADDRESS = "\n\n";

	static RecordedSignedOutPage read() {
		String[] addressAndText = resource().split(BLANK_LINE_AFTER_THE_ADDRESS, 2);
		return new RecordedSignedOutPage(addressAndText[0], addressAndText[1]);
	}

	private static String resource() {
		try (InputStream stream = RecordedSignedOutPage.class.getResourceAsStream(RECORDED)) {
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
