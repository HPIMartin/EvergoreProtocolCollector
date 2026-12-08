package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.domain.Entry;
import dev.schoenberg.evergore.protocolParser.domain.Item;

import static org.assertj.core.api.Assertions.assertThat;

class EntryFactoryTest {
	private static final String RIGHT_TO_LEFT_OVERRIDE = String.valueOf((char) 0x202e);

	private List<String> input;
	private LoggerSpy logger;
	private EntryFactory tested;

	@BeforeEach
	public void setup() {
		input = new ArrayList<>();
		logger = new LoggerSpy();
		tested = new EntryFactory(logger);
	}

	@Test
	void deduplicates() {
		input.add("11.12.2001 13:37 TestName Einlagerung");
		input.add("5 Drachenhaut");
		input.add("7 Drachenhaut");

		Entry e = tested.parseContent(input).orElseThrow();

		assertThat(e.items()).hasSize(1);
	}

	@Test
	void keepsTheBlueprintMarkOfAnItemLine() {
		input.add("11.12.2001 13:37 TestName Einlagerung");
		input.add("2 Kristall-Schwert (Plan)");

		Entry entry = tested.parseContent(input).orElseThrow();

		assertThat(entry.items()).containsExactly(new Item(2, "Kristall-Schwert (Plan)", 100));
	}

	@Test
	void keepsABlueprintApartFromTheItemItMakes() {
		input.add("11.12.2001 13:37 TestName Einlagerung");
		input.add("1 Kristall-Schwert (Plan)");
		input.add("1 Kristall-Schwert");

		Entry entry = tested.parseContent(input).orElseThrow();

		assertThat(entry.items()).containsExactlyInAnyOrder(new Item(1, "Kristall-Schwert (Plan)", 100), new Item(1, "Kristall-Schwert", 100));
	}

	@Test
	void warnsAndDropsATimestampedHeadlineWithNoKnownTransferType() {
		String headline = "01.01.2000 00:00 Name Auszahlung";
		input.add(headline);
		input.add("1 Gold");

		Optional<Entry> entry = tested.parseContent(input);

		assertThat(entry).isEmpty();
		assertThat(logger.warnMessages()).containsExactly("Dropping protocol entry: unmatched transfer type in headline: \"" + headline + "\"");
	}

	@Test
	void writesAHeadlineWithATurnedAroundTextQuotedAndEscapedIntoTheWarning() {
		input.add("01.01.2000 00:00 Na" + RIGHT_TO_LEFT_OVERRIDE + "me Auszahlung");
		input.add("1 Gold");

		tested.parseContent(input);

		assertThat(logger.warnMessages()).containsExactly("Dropping protocol entry: unmatched transfer type in headline: \"01.01.2000 00:00 Na\\u202eme Auszahlung\"");
	}

	@Test
	void writesAnItemLineWithATurnedAroundTextQuotedAndEscapedIntoTheWarning() {
		input.add("01.01.2000 00:00 Name Einlagerung");
		input.add(" Gh" + RIGHT_TO_LEFT_OVERRIDE + "ost");

		tested.parseContent(input);

		assertThat(logger.warnMessages()).contains("Skipping item line with an unparseable number: \" Gh\\u202eost\"");
	}

	@Test
	void writesAnEntryThatYieldsNoItemsWithATurnedAroundTextQuotedAndEscapedIntoTheWarning() {
		input.add("01.01.2000 00:00 Na" + RIGHT_TO_LEFT_OVERRIDE + "me Einlagerung");

		tested.parseContent(input);

		assertThat(logger.warnMessages()).containsExactly("Protocol entry yielded no parseable items: \"01.01.2000 00:00 Na\\u202eme Einlagerung\"");
	}
}
