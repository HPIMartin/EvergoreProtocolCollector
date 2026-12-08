package dev.schoenberg.evergore.protocolParser.acceptance.world;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.schoenberg.evergore.protocolParser.acceptance.world.GameStock.Row;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPages;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPart;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockReadFailure;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.GildenkassePageReader;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.StockPageReader;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.GILDENLAGER;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.STADTLAGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class GameStockTest {
	private final StockPageReader storageReader = new StockPageReader();
	private final GildenkassePageReader bankReader = new GildenkassePageReader();
	private final GameStock tested = new GameStock();

	@Test
	void holdsNothingAndNoGoldUntilTheScenarioSaysOtherwise() {
		StockPages pages = tested.pages();

		List<StockHolding> stadtlager = storageReader.read(STADTLAGER, pages.stadtlager());
		List<StockHolding> gildenlager = storageReader.read(GILDENLAGER, pages.gildenlager());
		long gildenkasse = bankReader.read(pages.guildBank());

		assertThat(stadtlager).isEmpty();
		assertThat(gildenlager).isEmpty();
		assertThat(gildenkasse).isZero();
	}

	@Test
	void servesTheRowsOfAStorageAsThePageReaderReadsThemBack() {
		tested.holds(STADTLAGER, List.of(Row.of("Eisenbarren", "", "", 12), Row.of("Kurzschwert", "100", "+1", 2), Row.of("Kristall-Schwert (Plan)", "", "", 3)));
		StockPages pages = tested.pages();

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager());

		assertThat(holdings)
				.containsExactly(new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 12),
						new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2),
						new StockHolding(STADTLAGER, "Kristall-Schwert (Plan)", Optional.empty(), Optional.empty(), 3));
	}

	@Test
	void servesTheStoragesApartFromEachOther() {
		tested.holds(STADTLAGER, List.of(Row.of("Eisenbarren", "", "", 12)));
		tested.holds(GILDENLAGER, List.of(Row.of("Kristall", "", "", 250)));
		StockPages pages = tested.pages();

		List<StockHolding> gildenlager = storageReader.read(GILDENLAGER, pages.gildenlager());

		assertThat(gildenlager).containsExactly(new StockHolding(GILDENLAGER, "Kristall", Optional.empty(), Optional.empty(), 250));
	}

	@Test
	void servesTheRowsOfMoreThanTwentyItemsOnSeveralPagesThatAddUp() {
		List<Row> rows = IntStream.rangeClosed(1, 45).mapToObj(number -> Row.of("Gut " + number, "", "", number)).toList();
		tested.holds(STADTLAGER, rows);
		StockPages pages = tested.pages();

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager());

		assertThat(pages.stadtlager()).hasSize(3);
		assertThat(holdings).hasSize(45);
	}

	@Test
	void servesTheRowsOfOneItemOfSeveralOwnersAsOneRowEach() {
		tested
				.holds(STADTLAGER, List
						.of(Row.of("Kurzschwert", "100", "+1", 1).ownedBy("Aurora", "Lagerzugriff"), Row.of("Kurzschwert", "100", "+1", 2).ownedBy("Boreas", "Kein Lagerzugriff")));
		StockPages pages = tested.pages();

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager());

		assertThat(holdings).containsExactly(new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 3));
		assertThat(String.join("\n", pages.stadtlager())).contains("Lagerzugriff Aurora", "Kein Lagerzugriff Boreas");
	}

	@Test
	void servesTheBalanceOfTheGildenkasse() {
		tested.gildenkasseHolds(2500);
		StockPages pages = tested.pages();

		long balance = bankReader.read(pages.guildBank());

		assertThat(balance).isEqualTo(2500);
	}

	@Test
	void servesAStockPageTheReaderCannotReadForTheStorageTheScenarioSpoiled() {
		tested.holds(STADTLAGER, List.of(Row.of("Eisenbarren", "", "", 12)));
		tested.servesAnUnreadablePageOf(STADTLAGER);
		StockPages pages = tested.pages();

		StockReadFailure failure = catchThrowableOfType(StockReadFailure.class, () -> storageReader.read(STADTLAGER, pages.stadtlager()));

		assertThat(failure.part()).isEqualTo(StockPart.STADTLAGER);
		assertThat(failure.row()).isEmpty();
	}

	@Test
	void keepsTheOtherStorageReadableWhenOneStoragePageIsSpoiled() {
		tested.holds(GILDENLAGER, List.of(Row.of("Kristall", "", "", 250)));
		tested.servesAnUnreadablePageOf(STADTLAGER);
		StockPages pages = tested.pages();

		List<StockHolding> gildenlager = storageReader.read(GILDENLAGER, pages.gildenlager());

		assertThat(gildenlager).containsExactly(new StockHolding(GILDENLAGER, "Kristall", Optional.empty(), Optional.empty(), 250));
	}

	@ParameterizedTest
	@EnumSource(Storage.class)
	void refusesToServeAStorageTheGameDoesNotServe(Storage storage) {
		tested.doesNotServe(storage);

		StockReadFailure failure = catchThrowableOfType(StockReadFailure.class, tested::pages);

		assertThat(failure.part()).isEqualTo(StockPart.of(storage));
		assertThat(failure.row()).isEmpty();
	}

	@ParameterizedTest
	@EnumSource(Storage.class)
	void announcesOneRowMoreThanItServes(Storage storage) {
		tested.holds(storage, List.of(Row.of("Eisenbarren", "", "", 12)));
		tested.servesFewerRowsThanItAnnounces(storage);
		List<String> served = pagesOf(tested.pages(), storage);

		StockReadFailure failure = catchThrowableOfType(StockReadFailure.class, () -> storageReader.read(storage, served));

		assertThat(failure.part()).isEqualTo(StockPart.of(storage));
		assertThat(failure.row()).isEmpty();
	}

	@ParameterizedTest
	@EnumSource(Storage.class)
	void servesARowWithNoNumberThatTheReaderNamesInItsFailure(Storage storage) {
		tested.holds(storage, List.of(Row.of("Eisenbarren", "", "", 12)));
		tested.servesTheRowWithNoNumber(storage, "abc Kristall");
		List<String> served = pagesOf(tested.pages(), storage);

		StockReadFailure failure = catchThrowableOfType(StockReadFailure.class, () -> storageReader.read(storage, served));

		assertThat(failure.part()).isEqualTo(StockPart.of(storage));
		assertThat(failure.row()).contains("abc Kristall");
	}

	@Test
	void refusesToServeTheGildenkasseTheGameDoesNotServe() {
		tested.doesNotServeTheGildenkasse();

		StockReadFailure failure = catchThrowableOfType(StockReadFailure.class, tested::pages);

		assertThat(failure.part()).isEqualTo(StockPart.GILDENKASSE);
		assertThat(failure.row()).isEmpty();
	}

	@Test
	void servesABankPageWhoseBalanceTheReaderCannotRead() {
		tested.servesAnUnreadableBalance();
		StockPages pages = tested.pages();

		StockReadFailure failure = catchThrowableOfType(StockReadFailure.class, () -> bankReader.read(pages.guildBank()));

		assertThat(failure.part()).isEqualTo(StockPart.GILDENKASSE);
	}

	@Test
	void failsForTheWholeStockWhileTheGameCannotBeReached() {
		tested.cutOff();

		StockReadFailure failure = catchThrowableOfType(StockReadFailure.class, tested::pages);

		assertThat(failure.part()).isEqualTo(StockPart.STOCK);
		assertThat(failure.row()).isEmpty();
	}

	@Test
	void servesAStorageAgainOnceTheGameServesItAgain() {
		tested.holds(STADTLAGER, List.of(Row.of("Eisenbarren", "", "", 12)));
		tested.servesTheRowWithNoNumber(STADTLAGER, "abc Eisenbarren");
		tested.doesNotServe(STADTLAGER);
		tested.servesAgain(STADTLAGER);
		StockPages pages = tested.pages();

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager());

		assertThat(holdings).containsExactly(new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 12));
	}

	@Test
	void takesNoTimeToReadUntilTheScenarioSaysOtherwise() {
		Duration takes = tested.readingTakes();

		assertThat(takes).isZero();
	}

	@Test
	void takesTheTimeToReadTheScenarioSet() {
		tested.takes(Duration.ofMinutes(3));

		Duration takes = tested.readingTakes();

		assertThat(takes).isEqualTo(Duration.ofMinutes(3));
	}

	@Test
	void servesTheLastStateTheScenarioSet() {
		tested.holds(STADTLAGER, List.of(Row.of("Eisenbarren", "", "", 12)));
		tested.holds(STADTLAGER, List.of(Row.of("Eisenbarren", "", "", 5)));
		StockPages pages = tested.pages();

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager());

		assertThat(holdings).containsExactly(new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 5));
	}

	private static List<String> pagesOf(StockPages pages, Storage storage) {
		return storage == STADTLAGER ? pages.stadtlager() : pages.gildenlager();
	}
}
