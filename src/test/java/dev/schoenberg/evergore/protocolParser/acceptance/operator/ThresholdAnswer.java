package dev.schoenberg.evergore.protocolParser.acceptance.operator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public final class ThresholdAnswer {
	private static final ObjectMapper JSON = new ObjectMapper();

	private final Answer answer;

	private ThresholdAnswer(Answer answer) {
		this.answer = answer;
	}

	public static ThresholdAnswer of(Answer answer) {
		return new ThresholdAnswer(answer);
	}

	public List<String> heldRows() {
		List<String> rows = new ArrayList<>();
		for (JsonNode item : node().path("items")) {
			if (!item.path("threshold").isNull()) {
				rows.add(String.join("|", item.path("item").asText(), item.path("quality").asText(), item.path("variant").asText(), item.path("threshold").asText()));
			}
		}
		return rows;
	}

	private JsonNode node() {
		try {
			return JSON.readTree(answer.body());
		} catch (IOException e) {
			throw new UncheckedIOException("The service answered " + answer.status() + " with a body that is no JSON: " + answer.body(), e);
		}
	}
}
