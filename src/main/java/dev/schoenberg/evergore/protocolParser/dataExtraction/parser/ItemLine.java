package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static dev.schoenberg.evergore.protocolParser.domain.BlueprintMark.MARK;

record ItemLine(String quantity, String name, Optional<String> quality, Optional<String> variant) {
	private static final String QUANTITY_GROUP = "quantity";
	private static final String NAME_GROUP = "name";
	private static final String QUALITY_GROUP = "quality";
	private static final String VARIANT_GROUP = "variant";
	private static final String BLUEPRINT_MARK = "(?:" + Pattern.quote(MARK.trim()) + "\\s*)?";
	private static final Pattern PATTERN = patternWithQualityDigits("*");
	private static final Pattern WHOLE_PATTERN = patternWithQualityDigits("+");

	private static Pattern patternWithQualityDigits(String repetition) {
		return Pattern
				.compile("^(?<" + QUANTITY_GROUP + ">\\d*) (?<" + NAME_GROUP + ">[^\\(+]*" + BLUEPRINT_MARK + ")(\\((?<" + QUALITY_GROUP + ">\\d" + repetition + ")\\))?\\s?(?<"
						+ VARIANT_GROUP + ">\\+1)?");
	}

	static Optional<ItemLine> parse(String line) {
		Matcher matcher = PATTERN.matcher(line);
		return matcher.find() ? Optional.of(read(matcher)) : Optional.empty();
	}

	static Optional<ItemLine> parseWhole(String line) {
		Matcher matcher = WHOLE_PATTERN.matcher(line);
		return matcher.matches() ? Optional.of(read(matcher)) : Optional.empty();
	}

	private static ItemLine read(Matcher matcher) {
		Optional<String> quality = Optional.ofNullable(matcher.group(QUALITY_GROUP)).filter(text -> !text.isEmpty());
		return new ItemLine(matcher.group(QUANTITY_GROUP), matcher.group(NAME_GROUP).trim(), quality, Optional.ofNullable(matcher.group(VARIANT_GROUP)));
	}
}
