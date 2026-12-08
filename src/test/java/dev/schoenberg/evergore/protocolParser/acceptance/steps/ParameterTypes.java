package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import io.cucumber.java.ParameterType;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.LedgerName;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.RosterName;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.ArrivalWay;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.StockAsker;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.StockQuestions;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;

import static dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocol.MINUTE;

public class ParameterTypes {
	private static final Pattern QUOTED_NAME = Pattern.compile("\"([^\"]+)\"");

	@ParameterType("\\d{2}\\.\\d{2}\\.\\d{4} \\d{2}:\\d{2}")
	public LocalDateTime moment(String text) {
		return LocalDateTime.parse(text, MINUTE);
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

	@ParameterType(StockQuestions.PHRASES)
	public String stockQuestion(String phrase) {
		return StockQuestions.of(phrase);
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
