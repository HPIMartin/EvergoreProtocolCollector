package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import io.cucumber.java.ParameterType;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.LedgerName;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.RosterName;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.ArrivalWay;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.StockAsker;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocol.MINUTE;

public class ParameterTypes {
	private static final Pattern QUOTED_NAME = Pattern.compile("\"([^\"]+)\"");
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");

	@ParameterType("\\d{2}\\.\\d{2}\\.\\d{4} \\d{2}:\\d{2}")
	public LocalDateTime moment(String text) {
		return LocalDateTime.parse(text, MINUTE);
	}

	@ParameterType("\\d{2}\\.\\d{2}\\.\\d{4}")
	public LocalDate date(String text) {
		return LocalDate.parse(text, DAY);
	}

	@ParameterType("active|dormant")
	public RosterName roster(String word) {
		return RosterName.of(word);
	}

	@ParameterType("the admin page|the health report")
	public Surface surface(String text) {
		return Surface.of(text);
	}

	@ParameterType("Stadtlager|Gildenlager")
	public Storage stockStorage(String word) {
		return Storage.valueOf(word.toUpperCase(Locale.ROOT));
	}

	@ParameterType("the stock|the (?:Stadtlager|Gildenlager|Gildenkasse)(?: with the row \"[^\"]*\")?")
	public String stockPart(String phrase) {
		return phrase;
	}

	@ParameterType(StockAsker.PHRASES)
	public StockAsker stockAsker(String phrase) {
		return StockAsker.of(phrase);
	}

	@ParameterType("\"[^\"]+\"(?:, \"[^\"]+\")* and \"[^\"]+\"")
	public List<String> namesWithAnd(String phrase) {
		return QUOTED_NAME.matcher(phrase).results().map(name -> name.group(1)).toList();
	}

	@ParameterType("bank|storage")
	public LedgerName ledger(String word) {
		return LedgerName.of(word);
	}

	@ParameterType("in the credit colour|in the debit colour|uncoloured")
	public Tone tone(String phrase) {
		return Tone.of(phrase);
	}

	@ParameterType(ArrivalWay.PHRASES)
	public ArrivalWay way(String phrase) {
		return ArrivalWay.of(phrase);
	}

	@ParameterType("not marked for HTTPS only|marked for HTTPS only")
	public Boolean mark(String phrase) {
		return "marked for HTTPS only".equals(phrase);
	}

	@ParameterType("ascending|descending")
	public String direction(String word) {
		return word;
	}
}
