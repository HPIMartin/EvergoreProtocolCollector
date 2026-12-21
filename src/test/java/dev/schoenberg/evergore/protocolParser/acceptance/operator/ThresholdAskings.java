package dev.schoenberg.evergore.protocolParser.acceptance.operator;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

public final class ThresholdAskings {
	public static final String PATH = "/api/v1/thresholds";
	public static final String REQUEST_PHRASES = "sets the threshold of \"[^\"]*\"(?: of quality \\d+)? to (?:\\d+(?:\\.\\d+)?|the text \"[^\"]*\")"
			+ "|sets something that is no threshold at all|removes the threshold of \"[^\"]*\"|asks for the guild's restock thresholds";
	public static final String ORDER_PHRASES = "set the threshold of \"[^\"]*\"(?: of quality \\d+)? to \\d+|remove the threshold of \"[^\"]*\"";

	private static final ObjectMapper JSON = new ObjectMapper();
	private static final String THE_ASK = "asks for the guild's restock thresholds";
	private static final String NO_THRESHOLD_AT_ALL = "sets something that is no threshold at all";
	private static final String TEXT_THAT_IS_NO_JSON = "this is no threshold";
	private static final Pattern SETTING_OR_REMOVAL = Pattern.compile("(sets|removes) the threshold of \"([^\"]*)\"(?: of quality (\\d+))?(?: to (.+))?");
	private static final Pattern THE_TEXT = Pattern.compile("the text \"([^\"]*)\"");

	private ThresholdAskings() {}

	public static Asking of(String phrase) {
		if (THE_ASK.equals(phrase)) {
			return Asking.get(PATH);
		}
		if (NO_THRESHOLD_AT_ALL.equals(phrase)) {
			return Asking.put(PATH, TEXT_THAT_IS_NO_JSON);
		}
		Matcher matched = SETTING_OR_REMOVAL.matcher(phrase);
		if (!matched.matches()) {
			throw new IllegalArgumentException("The scenario asks for the thresholds in no way the steps know: " + phrase);
		}
		Optional<Integer> quality = Optional.ofNullable(matched.group(3)).map(Integer::valueOf);
		Object threshold = "removes".equals(matched.group(1)) ? null : numberOrTextIn(matched.group(4));
		return Asking.put(PATH, body(matched.group(2), quality, Optional.empty(), threshold));
	}

	public static Asking ofOrder(String order) {
		return of(order.replaceFirst("^set ", "sets ").replaceFirst("^remove ", "removes "));
	}

	public static Asking setting(String item, Optional<Integer> quality, Optional<String> variant, Optional<Integer> threshold) {
		return Asking.put(PATH, body(item, quality, variant, threshold.orElse(null)));
	}

	private static Object numberOrTextIn(String written) {
		Matcher text = THE_TEXT.matcher(written);
		if (text.matches()) {
			return text.group(1);
		}
		if (written.contains(".")) {
			return Double.valueOf(written);
		}
		return Long.valueOf(written);
	}

	private static String body(String item, Optional<Integer> quality, Optional<String> variant, Object threshold) {
		Map<String, Object> fields = new LinkedHashMap<>();
		fields.put("item", item);
		quality.ifPresent(value -> fields.put("quality", value));
		variant.ifPresent(value -> fields.put("variant", value));
		fields.put("threshold", threshold);
		try {
			return JSON.writeValueAsString(fields);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException(e);
		}
	}
}
