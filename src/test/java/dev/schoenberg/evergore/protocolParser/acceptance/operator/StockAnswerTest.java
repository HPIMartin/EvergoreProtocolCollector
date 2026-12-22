package dev.schoenberg.evergore.protocolParser.acceptance.operator;

import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class StockAnswerTest {
	private static final String READING = "{\"readAt\":\"2026-01-02T04:00:00Z\",\"gildenkasse\":2500,\"holdings\":["
			+ "{\"storage\":\"stadtlager\",\"item\":\"Kurzschwert\",\"quality\":100,\"variant\":\"+1\",\"quantity\":2},"
			+ "{\"storage\":\"gildenlager\",\"item\":\"Kristall\",\"quantity\":250}]}";

	private static final String READING_WITH_A_CATEGORY = "{\"readAt\":\"2026-01-02T04:00:00Z\",\"gildenkasse\":2500,\"holdings\":["
			+ "{\"storage\":\"stadtlager\",\"item\":\"Kurzschwert\",\"quality\":100,\"variant\":\"+1\",\"category\":\"Schwerter\",\"quantity\":2},"
			+ "{\"storage\":\"gildenlager\",\"item\":\"Kristall\",\"quantity\":250}]}";

	@Test
	void readsTheMomentAndTheGoldOfAReading() {
		StockAnswer tested = StockAnswer.of(answer(200, READING));

		String readAt = tested.readAt();
		long gildenkasse = tested.gildenkasse();

		assertThat(readAt).isEqualTo("2026-01-02T04:00:00Z");
		assertThat(gildenkasse).isEqualTo(2500);
	}

	@Test
	void readsEachHoldingAsARowWithTheStorageNamedAsTheScenariosNameIt() {
		StockAnswer tested = StockAnswer.of(answer(200, READING));

		List<String> rows = tested.holdingRows();

		assertThat(rows).containsExactly("Stadtlager|Kurzschwert|100|+1|2", "Gildenlager|Kristall|||250");
	}

	@Test
	void readsEachHoldingAsARowWithItsCategoryAfterItsStorageAndAnEmptyCellWhereTheAnswerNamesNone() {
		StockAnswer tested = StockAnswer.of(answer(200, READING_WITH_A_CATEGORY));

		List<String> rows = tested.holdingRowsWithTheirCategory();

		assertThat(rows).containsExactly("Stadtlager|Schwerter|Kurzschwert|100|+1|2", "Gildenlager||Kristall|||250");
	}

	@Test
	void readsTheMomentsInTheOrderTheyAreGiven() {
		StockAnswer tested = StockAnswer.of(answer(200, "{\"moments\":[\"2026-01-03T04:00:00Z\",\"2026-01-02T04:00:00Z\"]}"));

		List<String> moments = tested.moments();

		assertThat(moments).containsExactly("2026-01-03T04:00:00Z", "2026-01-02T04:00:00Z");
	}

	@Test
	void keepsTheStatusAndTheBodyOfTheAnswer() {
		StockAnswer tested = StockAnswer.of(answer(404, ""));

		assertThat(tested.status()).isEqualTo(404);
		assertThat(tested.body()).isEmpty();
	}

	@Test
	void namesTheBodyWhenItIsNoJson() {
		StockAnswer tested = StockAnswer.of(answer(200, "{not json"));

		Throwable failure = catchThrowable(tested::readAt);

		assertThat(failure).isInstanceOf(UncheckedIOException.class).hasMessageContaining("{not json");
	}

	private static Answer answer(int status, String body) {
		return new Answer(status, body, Map.of());
	}
}
