package dev.schoenberg.evergore.protocolParser.acceptance.world;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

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
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.StorageStock;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding.COUNTED_UNDER_NONE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.GILDENLAGER;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.STADTLAGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;

class GameStockTest {
	private final StockPageReader storageReader = new StockPageReader();
	private final GildenkassePageReader bankReader = new GildenkassePageReader();
	private final GameStock tested = new GameStock();

	@Test
	void holdsNothingAndNoGoldUntilTheScenarioSaysOtherwise() {
		StockPages pages = tested.pages();

		List<StockHolding> stadtlager = storageReader.read(STADTLAGER, pages.stadtlager()).holdings();
		List<StockHolding> gildenlager = storageReader.read(GILDENLAGER, pages.gildenlager()).holdings();
		long gildenkasse = bankReader.read(pages.guildBank());

		assertThat(stadtlager).isEmpty();
		assertThat(gildenlager).isEmpty();
		assertThat(gildenkasse).isZero();
	}

	@Test
	void servesTheRowsOfAStorageAsThePageReaderReadsThemBack() {
		tested.holds(STADTLAGER, List.of(Row.of("Eisenbarren", "", "", 12), Row.of("Kurzschwert", "100", "+1", 2), Row.of("Kristall-Schwert (Plan)", "", "", 3)));
		StockPages pages = tested.pages();

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager()).holdings();

		assertThat(holdings)
				.containsExactly(new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 12, Optional.of("Handwerksmaterial")),
						new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2, Optional.of("Handwerksmaterial")),
						new StockHolding(STADTLAGER, "Kristall-Schwert (Plan)", Optional.empty(), Optional.empty(), 3, Optional.of("Baupläne")));
	}

	@Test
	void servesTheStoragesApartFromEachOther() {
		tested.holds(STADTLAGER, List.of(Row.of("Eisenbarren", "", "", 12)));
		tested.holds(GILDENLAGER, List.of(Row.of("Kristall", "", "", 250)));
		StockPages pages = tested.pages();

		List<StockHolding> gildenlager = storageReader.read(GILDENLAGER, pages.gildenlager()).holdings();

		assertThat(gildenlager).containsExactly(new StockHolding(GILDENLAGER, "Kristall", Optional.empty(), Optional.empty(), 250, Optional.of("Handwerksmaterial")));
	}

	@Test
	void servesARowInTheCategoryTheScenarioNamesForIt() {
		tested.holds(STADTLAGER, List.of(Row.of("Kurzschwert", "100", "+1", 2).inCategory("Schwerter"), Row.of("Mystischer Pfeil", "", "", 7).inCategory("Munition - Bögen")));
		StockPages pages = tested.pages();

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager()).holdings();

		assertThat(holdings).extracting(StockHolding::category).containsExactly(Optional.of("Schwerter"), Optional.of("Munition - Bögen"));
	}

	@Test
	void servesTheRowsOfAStorageInTheOrderOfTheGamesCategoriesWithAmmunitionLast() {
		tested
				.holds(STADTLAGER,
						List
								.of(Row.of("Mystischer Pfeil", "", "", 7).inCategory("Munition - Bögen"), Row.of("Kristall", "", "", 3).inCategory("Edelsteine"),
										Row.of("Eisenbarren", "", "", 12).inCategory("Rohstoffe"), Row.of("Kurzschwert", "100", "+1", 2).inCategory("Schwerter")));
		StockPages pages = tested.pages();

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager()).holdings();

		assertThat(holdings)
				.extracting(StockHolding::item, StockHolding::category)
				.containsExactly(tuple("Kurzschwert", Optional.of("Schwerter")), tuple("Eisenbarren", Optional.of("Rohstoffe")), tuple("Kristall", Optional.of("Edelsteine")),
						tuple("Mystischer Pfeil", Optional.of("Munition - Bögen")));
	}

	@Test
	void servesTheRowsOfNoCategoryBeforeTheOthersAndCountsThemUnderNone() {
		tested
				.holds(STADTLAGER,
						List.of(Row.of("Kurzschwert", "100", "+1", 2).inCategory("Schwerter"), Row.of("Übungsstück-Adamantrüstung", "", "+1", 3).inCategory(COUNTED_UNDER_NONE)));
		StockPages pages = tested.pages();

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager()).holdings();

		assertThat(holdings)
				.extracting(StockHolding::item, StockHolding::category)
				.containsExactly(tuple("Übungsstück-Adamantrüstung", Optional.of(COUNTED_UNDER_NONE)), tuple("Kurzschwert", Optional.of("Schwerter")));
		assertThat(pages.stadtlager().getFirst().lines()).contains("Schwerter (1)").doesNotContain(" (1)");
	}

	@Test
	void servesACategoryWhoseRowsRunOverThePageBoundary() {
		List<Row> swords = IntStream.rangeClosed(1, 25).mapToObj(number -> Row.of("Schwert " + number, "100", "", 1).inCategory("Schwerter")).toList();
		List<Row> daggers = IntStream.rangeClosed(1, 20).mapToObj(number -> Row.of("Dolch " + number, "100", "", 1).inCategory("Dolche")).toList();
		tested.holds(STADTLAGER, Stream.concat(daggers.stream(), swords.stream()).toList());
		StockPages pages = tested.pages();

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager()).holdings();

		List<Optional<String>> expected = Stream
				.concat(Collections.nCopies(25, Optional.of("Schwerter")).stream(), Collections.nCopies(20, Optional.of("Dolche")).stream())
				.toList();
		assertThat(pages.stadtlager()).hasSize(3);
		assertThat(holdings).extracting(StockHolding::category).containsExactlyElementsOf(expected);
	}

	@ParameterizedTest
	@EnumSource(Storage.class)
	void countsMoreRowsUnderItsCategoriesThanItAnnounces(Storage storage) {
		tested.holds(storage, List.of(Row.of("Eisenbarren", "", "", 12)));
		tested.countsMoreRowsUnderItsCategoriesThanItAnnounces(storage);
		List<String> served = pagesOf(tested.pages(), storage);

		StorageStock read = storageReader.read(storage, served);

		assertThat(read.categoriesFit()).isFalse();
		assertThat(read.holdings()).containsExactly(uncategorised(storage, "Eisenbarren", 12));
	}

	@ParameterizedTest
	@EnumSource(Storage.class)
	void countsFewerRowsUnderItsCategoriesThanItAnnounces(Storage storage) {
		tested.holds(storage, List.of(Row.of("Eisenbarren", "", "", 12)));
		tested.countsFewerRowsUnderItsCategoriesThanItAnnounces(storage);
		List<String> served = pagesOf(tested.pages(), storage);

		StorageStock read = storageReader.read(storage, served);

		assertThat(read.categoriesFit()).isFalse();
		assertThat(read.holdings()).containsExactly(uncategorised(storage, "Eisenbarren", 12));
	}

	@ParameterizedTest
	@EnumSource(Storage.class)
	void countsARowUnderAnotherCategoryThanTheKindItNames(Storage storage) {
		tested.holds(storage, List.of(Row.of("Eisenbarren", "", "", 12)));
		tested.countsARowUnderAnotherCategoryThanItsKind(storage);
		List<String> served = pagesOf(tested.pages(), storage);

		StorageStock read = storageReader.read(storage, served);

		assertThat(read.categoriesFit()).isFalse();
		assertThat(read.holdings()).containsExactly(uncategorised(storage, "Eisenbarren", 12));
	}

	@ParameterizedTest
	@EnumSource(Storage.class)
	void splitsAnItemIntoARowUnderEachOfTwoCategoriesNeitherNamingItsKind(Storage storage) {
		tested.holds(storage, List.of(Row.of("Eisenbarren", "", "", 12).inCategory("Rohstoffe"), Row.of("Zwirn", "", "", 5)));
		tested.splits(storage, "Zwirn", List.of(Row.of("Zwirn", "", "", 2).inCategory("Rohstoffe"), Row.of("Zwirn", "", "", 3).inCategory("Handwerksmaterial")));
		List<String> served = pagesOf(tested.pages(), storage);

		StorageStock read = storageReader.read(storage, served);

		assertThat(served.getFirst().lines())
				.contains("Rohstoffe (2)", "Handwerksmaterial (1)", "2 Zwirn", "3 Zwirn")
				.doesNotContain("Handwerksmaterial (Verarbeitung ab Stufe 0)");
		assertThat(read.categoriesFit()).isFalse();
		assertThat(read.holdings()).containsExactly(uncategorised(storage, "Eisenbarren", 12), uncategorised(storage, "Zwirn", 5));
	}

	@Test
	void servesTheRowsOfMoreThanTwentyItemsOnSeveralPagesThatAddUp() {
		List<Row> rows = IntStream.rangeClosed(1, 45).mapToObj(number -> Row.of("Gut " + number, "", "", number)).toList();
		tested.holds(STADTLAGER, rows);
		StockPages pages = tested.pages();

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager()).holdings();

		assertThat(pages.stadtlager()).hasSize(3);
		assertThat(holdings).hasSize(45);
	}

	@Test
	void servesTheRowsOfOneItemOfSeveralOwnersAsOneRowEach() {
		tested
				.holds(STADTLAGER, List
						.of(Row.of("Kurzschwert", "100", "+1", 1).ownedBy("Aurora", "Lagerzugriff"), Row.of("Kurzschwert", "100", "+1", 2).ownedBy("Boreas", "Kein Lagerzugriff")));
		StockPages pages = tested.pages();

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager()).holdings();

		assertThat(holdings).containsExactly(new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 3, Optional.of("Handwerksmaterial")));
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

		List<StockHolding> gildenlager = storageReader.read(GILDENLAGER, pages.gildenlager()).holdings();

		assertThat(gildenlager).containsExactly(new StockHolding(GILDENLAGER, "Kristall", Optional.empty(), Optional.empty(), 250, Optional.of("Handwerksmaterial")));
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
	void servesItsPagesAgainOnceTheGameCanBeReachedAgain() {
		tested.cutOff();
		tested.reconnect();

		Throwable failure = catchThrowable(tested::pages);

		assertThat(failure).isNull();
	}

	@Test
	void servesAStorageAgainOnceTheGameServesItAgain() {
		tested.holds(STADTLAGER, List.of(Row.of("Eisenbarren", "", "", 12)));
		tested.servesTheRowWithNoNumber(STADTLAGER, "abc Eisenbarren");
		tested.doesNotServe(STADTLAGER);
		tested.servesAgain(STADTLAGER);
		StockPages pages = tested.pages();

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager()).holdings();

		assertThat(holdings).containsExactly(new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 12, Optional.of("Handwerksmaterial")));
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

		List<StockHolding> holdings = storageReader.read(STADTLAGER, pages.stadtlager()).holdings();

		assertThat(holdings).containsExactly(new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 5, Optional.of("Handwerksmaterial")));
	}

	private static List<String> pagesOf(StockPages pages, Storage storage) {
		return storage == STADTLAGER ? pages.stadtlager() : pages.gildenlager();
	}

	private static StockHolding uncategorised(Storage storage, String item, int quantity) {
		return new StockHolding(storage, item, Optional.empty(), Optional.empty(), quantity, Optional.empty());
	}
}
