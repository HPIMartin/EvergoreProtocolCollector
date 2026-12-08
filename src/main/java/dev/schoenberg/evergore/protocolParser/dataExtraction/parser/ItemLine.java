package dev.schoenberg.evergore.protocolParser.dataExtraction.parser;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static dev.schoenberg.evergore.protocolParser.domain.BlueprintMark.MARK;

record ItemLine(String quantity, String name, Optional<String> quality) {
	private static final String QUANTITY_GROUP = "quantity";
	private static final String NAME_GROUP = "name";
	private static final String QUALITY_GROUP = "quality";
	private static final String BLUEPRINT_MARK = "(?:" + Pattern.quote(MARK.trim()) + "\\s*)?";
	private static final Pattern PATTERN = Pattern
			.compile("^(?<" + QUANTITY_GROUP + ">\\d*) (?<" + NAME_GROUP + ">[^\\(+]*" + BLUEPRINT_MARK + ")(\\((?<" + QUALITY_GROUP + ">\\d*)\\))?\\s?(\\+1)?");

	static Optional<ItemLine> parse(String line) {
		Matcher matcher = PATTERN.matcher(line);
		if (!matcher.find()) {
			return Optional.empty();
		}
		Optional<String> quality = Optional.ofNullable(matcher.group(QUALITY_GROUP)).filter(text -> !text.isEmpty());
		return Optional.of(new ItemLine(matcher.group(QUANTITY_GROUP), matcher.group(NAME_GROUP).trim(), quality));
	}
}
