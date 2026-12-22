package dev.schoenberg.evergore.protocolParser.acceptance.operator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public final class StockAnswer {
	private static final ObjectMapper JSON = new ObjectMapper();

	private final Answer answer;

	private StockAnswer(Answer answer) {
		this.answer = answer;
	}

	public static StockAnswer of(Answer answer) {
		return new StockAnswer(answer);
	}

	public int status() {
		return answer.status();
	}

	public String body() {
		return answer.body();
	}

	public String readAt() {
		return node().path("readAt").asText();
	}

	public long gildenkasse() {
		return node().path("gildenkasse").asLong();
	}

	public List<String> holdingRows() {
		return holdingsAs(holding -> String
				.join("|", storageName(holding.path("storage").asText()), holding.path("item").asText(), holding.path("quality").asText(), holding.path("variant").asText(),
						holding.path("quantity").asText()));
	}

	public List<String> holdingRowsWithTheirCategory() {
		return holdingsAs(holding -> String
				.join("|", storageName(holding.path("storage").asText()), holding.path("category").asText(), holding.path("item").asText(), holding.path("quality").asText(),
						holding.path("variant").asText(), holding.path("quantity").asText()));
	}

	private List<String> holdingsAs(Function<JsonNode, String> row) {
		List<String> rows = new ArrayList<>();
		node().path("holdings").forEach(holding -> rows.add(row.apply(holding)));
		return rows;
	}

	public List<String> moments() {
		List<String> moments = new ArrayList<>();
		node().path("moments").forEach(moment -> moments.add(moment.asText()));
		return moments;
	}

	private JsonNode node() {
		try {
			return JSON.readTree(answer.body());
		} catch (IOException e) {
			throw new UncheckedIOException("The service answered " + answer.status() + " with a body that is no JSON: " + answer.body(), e);
		}
	}

	private static String storageName(String wireName) {
		return wireName.substring(0, 1).toUpperCase(Locale.ROOT) + wireName.substring(1);
	}
}
