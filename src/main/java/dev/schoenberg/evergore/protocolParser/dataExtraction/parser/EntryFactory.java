package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.schoenberg.evergore.protocolParser.LogText;
import dev.schoenberg.evergore.protocolParser.Logger;
import dev.schoenberg.evergore.protocolParser.businessLogic.base.TransferType;
import dev.schoenberg.evergore.protocolParser.domain.Entry;
import dev.schoenberg.evergore.protocolParser.domain.Item;

import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.APP_ZONE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.ENTNAHME_TYPE_WORD;
import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.GROUP_NAME_AVATAR;
import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.GROUP_NAME_DATE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.GROUP_NAME_TYPE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.Constants.LAGER_EINTRAG_START;

public class EntryFactory {
	// Stricter than LAGER_EINTRAG_BOUNDARY (literal dots) to tell an unknown type apart from a malformed date when warning.
	private static final Pattern TIMESTAMPED_HEADLINE = Pattern.compile("^\\d{2}\\.\\d{2}\\.\\d{4} \\d{2}:\\d{2}.*");

	private final Logger logger;

	public EntryFactory(Logger logger) {
		this.logger = logger;
	}

	public Optional<Entry> parseContent(List<String> rawContent) {
		String headline = rawContent.get(0);
		List<Item> items = parseItems(rawContent.subList(1, rawContent.size()));
		Optional<Entry> entry = generateEntry(headline, items);
		if (entry.isPresent() && items.isEmpty()) {
			logger.warn("Protocol entry yielded no parseable items: " + LogText.quoted(headline));
		}
		return entry;
	}

	private Optional<Entry> generateEntry(String headline, List<Item> items) {
		Pattern pattern = Pattern.compile(LAGER_EINTRAG_START);
		Matcher matcher = pattern.matcher(headline);
		if (!matcher.find()) {
			if (TIMESTAMPED_HEADLINE.matcher(headline).matches()) {
				logger.warn("Dropping protocol entry: unmatched transfer type in headline: " + LogText.quoted(headline));
			} else {
				logger.warn("Dropping protocol entry: malformed headline: " + LogText.quoted(headline));
			}
			return Optional.empty();
		}
		String avatar = matcher.group(GROUP_NAME_AVATAR);
		DateTimeFormatter formatter = new DateTimeFormatterBuilder().appendPattern("dd.MM.yyyy HH:mm").toFormatter().withZone(APP_ZONE);
		Instant date;
		try {
			date = formatter.parse(matcher.group(GROUP_NAME_DATE), Instant::from);
		} catch (DateTimeParseException e) {
			logger.warn("Dropping protocol entry: out-of-range date in headline: " + LogText.quoted(headline));
			return Optional.empty();
		}

		if (ENTNAHME_TYPE_WORD.equals(matcher.group(GROUP_NAME_TYPE))) {
			return Optional.of(new Entry(avatar.trim(), date, items, TransferType.ENTNAHME));
		}
		return Optional.of(new Entry(avatar.trim(), date, items, TransferType.EINLAGERUNG));
	}

	private List<Item> parseItems(List<String> rawItems) {
		List<Item> items = new ArrayList<>();
		for (String rawItem : rawItems) {
			if ("Impressum".equals(rawItem)) {
				break;
			}
			Optional<ItemLine> line = ItemLine.parse(rawItem);
			if (line.isPresent()) {
				Optional<Item> parsed = toItem(line.get());
				if (parsed.isEmpty()) {
					logger.warn("Skipping item line with an unparseable number: " + LogText.quoted(rawItem));
				} else {
					items.add(parsed.get());
				}
			}
		}

		return deduplicate(items);
	}

	private Optional<Item> toItem(ItemLine line) {
		try {
			return Optional.of(new Item(Integer.parseInt(line.quantity()), line.name(), parseQuality(line.quality())));
		} catch (NumberFormatException e) {
			return Optional.empty();
		}
	}

	private List<Item> deduplicate(List<Item> items) {
		List<Item> filtered = new ArrayList<>();
		for (Item item : items) {
			Optional<Item> any = filtered.stream().filter(x -> x.name().equals(item.name()) && x.quality() == item.quality()).findAny();
			Item toAdd;
			if (any.isPresent()) {
				Item found = any.get();
				toAdd = new Item(found.quantity() + item.quantity(), found.name(), found.quality());
				filtered.remove(found);
			} else {
				toAdd = item;
			}
			filtered.add(toAdd);
		}
		return filtered;
	}

	private int parseQuality(Optional<String> quality) {
		return quality.map(Integer::parseInt).orElse(100);
	}
}
