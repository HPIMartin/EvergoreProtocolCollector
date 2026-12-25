package dev.schoenberg.evergore.protocolParser.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.Step;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.StockOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockCourse;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockReading;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage;
import dev.schoenberg.evergore.protocolParser.dataExtraction.GameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.RecordingGameSession;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPageSource;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPageTexts;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPages;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockPart;
import dev.schoenberg.evergore.protocolParser.dataExtraction.StockReadFailure;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.GildenkassePageReader;
import dev.schoenberg.evergore.protocolParser.dataExtraction.parser.StockPageReader;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding.COUNTED_UNDER_NONE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.GILDENLAGER;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.STADTLAGER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class GuildStockReadingTest {
	private static final Instant START = Instant.parse("2026-01-02T04:00:00.123456789Z");
	private static final Instant START_IN_MILLIS = Instant.parse("2026-01-02T04:00:00.123Z");
	private static final String FAILED = "Reading the guild's stock failed";

	private final SteppingClock clock = new SteppingClock(START);
	private final LoggerSpy logger = new LoggerSpy();
	private final LastRunStatus lastRunStatus = new LastRunStatus();
	private final KeptReadings readings = new KeptReadings();
	private final RecordingGameSession heldSession = new RecordingGameSession();
	private GameSessionHolder holder;
	private StockPages pages;
	private Optional<GameSession> askedWith;
	private Duration loadTakes = Duration.ZERO;
	private RuntimeException loadFailure;
	private GuildStockReading tested;

	@BeforeEach
	void setup() {
		holder = new GameSessionHolder(() -> heldSession, logger);
		pages = new StockPages(storagePages(STADTLAGER, "12 Eisenbarren", "2 Kurzschwert (100) +1"), storagePages(GILDENLAGER, "250 Kristall"), StockPageTexts.bank(2500));
		StockPageSource source = handedIn -> {
			askedWith = handedIn;
			clock.passes(loadTakes);
			if (loadFailure != null) {
				throw loadFailure;
			}
			return pages;
		};
		tested = new GuildStockReading(source, holder, new StockPageReader(), new GildenkassePageReader(), readings, lastRunStatus, clock, logger);
	}

	@Test
	void keepsTheStockOfBothStoragesAndTheGildenkasseAsOneReading() {
		tested.run();

		assertThat(readings.kept)
				.containsExactly(new StockReading(START_IN_MILLIS, 2500, List
						.of(holding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 12), holding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2),
								holding(GILDENLAGER, "Kristall", Optional.empty(), Optional.empty(), 250))));
	}

	@Test
	void answersReadAtTheMomentTheReadingEnded() {
		loadTakes = Duration.ofMinutes(3);

		Step<StockOutcome> answered = tested.run();

		assertThat(answered).isEqualTo(new Step<>(StockOutcome.READ, START.plus(loadTakes)));
	}

	@Test
	void answersNotReadAtTheMomentTheFailureHappenedAndDatesTheFailureWithTheSameMoment() {
		loadTakes = Duration.ofMinutes(3);
		loadFailure = new StockReadFailure(StockPart.GILDENLAGER, Optional.empty());

		Step<StockOutcome> answered = tested.run();
		Optional<Instant> dated = lastRunStatus.snapshot().lastStockReadingFailure();

		assertThat(answered).isEqualTo(new Step<>(StockOutcome.NOT_READ, START.plus(loadTakes)));
		assertThat(dated).contains(answered.at());
	}

	@Test
	void answersNotReadWhereAnUnexpectedFailureStopsTheReading() {
		loadFailure = new IllegalStateException("something broke");

		Step<StockOutcome> answered = tested.run();

		assertThat(answered).isEqualTo(new Step<>(StockOutcome.NOT_READ, START));
	}

	@Test
	void answersNotReadWhereTheReadingCannotBeKept() {
		readings.refuse(new IllegalStateException("database is locked"));

		Step<StockOutcome> answered = tested.run();

		assertThat(answered).isEqualTo(new Step<>(StockOutcome.NOT_READ, START));
	}

	@Test
	void keepsAnEmptyStockAsAReadingWithoutItems() {
		pages = new StockPages(storagePages(STADTLAGER), storagePages(GILDENLAGER), StockPageTexts.bank(0));

		tested.run();

		assertThat(readings.kept).containsExactly(new StockReading(START_IN_MILLIS, 0, List.of()));
	}

	@Test
	void datesTheReadingByTheMomentItStartedAtMillisecondsNotByTheMomentItEnded() {
		loadTakes = Duration.ofMinutes(3);

		tested.run();

		assertThat(readings.kept).extracting(StockReading::readAt).containsExactly(START_IN_MILLIS);
	}

	@Test
	void datesAReadingThatRunsPastMidnightByTheMomentItStartedAt() {
		Instant shortBeforeMidnight = Instant.parse("2026-01-02T23:59:59.900Z");
		clock.setTo(shortBeforeMidnight);
		loadTakes = Duration.ofSeconds(2);

		tested.run();

		assertThat(readings.kept).extracting(StockReading::readAt).containsExactly(shortBeforeMidnight);
	}

	@Test
	void handsTheSessionTheHolderHoldsToThePageSource() {
		holder.open();

		tested.run();

		assertThat(askedWith).containsSame(heldSession);
	}

	@Test
	void handsNoSessionToThePageSourceWhenTheHolderHoldsNone() {
		tested.run();

		assertThat(askedWith).isEmpty();
	}

	@Test
	void recordsNoFailureForAReadingThatSucceeds() {
		tested.run();

		assertThat(lastRunStatus.snapshot().lastStockReadingFailure()).isEmpty();
		assertThat(logger.errorMessages()).isEmpty();
	}

	@ParameterizedTest(name = "a failed read of {0} is logged as: {1}")
	@CsvSource(delimiter = '|', value = {"STOCK|Reading the guild's stock failed; no reading is kept.",
			"STADTLAGER|Reading the guild's stock failed at the Stadtlager; no reading is kept.",
			"GILDENLAGER|Reading the guild's stock failed at the Gildenlager; no reading is kept.",
			"GILDENKASSE|Reading the guild's stock failed at the Gildenkasse; no reading is kept."})
	void keepsNothingAndNamesThePartWhenThePageSourceFailsAtIt(StockPart part, String logged) {
		loadFailure = new StockReadFailure(part, Optional.empty());

		tested.run();

		assertThat(readings.kept).isEmpty();
		assertThat(logger.errorMessages()).containsExactly(logged);
	}

	@Test
	void namesTheRowAQuotedOneLineWhenAStorageHasARowItCannotRead() {
		loadFailure = new StockReadFailure(StockPart.GILDENLAGER, Optional.of("abc Kristall\nINFO forged line"));

		tested.run();

		assertThat(logger.errorMessages()).containsExactly(FAILED + " at the Gildenlager, at the row \"abc Kristall\\u000aINFO forged line\"; no reading is kept.");
	}

	@ParameterizedTest
	@CsvSource({"STADTLAGER, Stadtlager", "GILDENLAGER, Gildenlager"})
	void keepsTheReadingAndWarnsOfTheOneStorageWhoseCategoriesDoNotFitItsRows(Storage storage, String name) {
		pages = new StockPages(storage == STADTLAGER ? miscounted(pages.stadtlager()) : pages.stadtlager(),
				storage == GILDENLAGER ? miscounted(pages.gildenlager()) : pages.gildenlager(), pages.guildBank());

		tested.run();

		assertThat(readings.kept).hasSize(1);
		assertThat(readings.kept.getFirst().holdings()).hasSize(3).allSatisfy(holding -> assertThat(holding.category().isEmpty()).isEqualTo(holding.storage() == storage));
		assertThat(logger.warnMessages()).containsExactly("The categories of the " + name + " do not fit its rows; its stock is kept without them.");
		assertThat(logger.errorMessages()).isEmpty();
		assertThat(lastRunStatus.snapshot().lastStockReadingFailure()).isEmpty();
	}

	@Test
	void warnsOfBothStoragesWhereTheCategoriesOfBothDoNotFit() {
		pages = new StockPages(miscounted(pages.stadtlager()), miscounted(pages.gildenlager()), pages.guildBank());

		tested.run();

		assertThat(readings.kept).hasSize(1);
		assertThat(logger.warnMessages()).hasSize(2);
		assertThat(logger.warnMessages().getFirst()).contains("Stadtlager");
		assertThat(logger.warnMessages().getLast()).contains("Gildenlager");
	}

	@Test
	void warnsOfNoStorageWhereNoReadingIsKept() {
		pages = new StockPages(miscounted(pages.stadtlager()), pages.gildenlager(), "Bankfach Gildenkasse Einstellungen\nCharakter 1098 Gold Gold");

		tested.run();

		assertThat(readings.kept).isEmpty();
		assertThat(logger.warnMessages()).isEmpty();
	}

	@Test
	void warnsOfNothingWhereAnItemIsCountedUnderNoCategory() {
		pages = new StockPages(StockPageTexts.pages(List.of(StockPageTexts.row(STADTLAGER, "3 Übungsstück-Adamantrüstung +1", "Lagerzugriff Nilda", COUNTED_UNDER_NONE))),
				pages.gildenlager(), pages.guildBank());

		tested.run();

		assertThat(readings.kept).hasSize(1);
		assertThat(logger.warnMessages()).isEmpty();
	}

	@Test
	void keepsNothingAndNamesTheStorageWhoseRowsDoNotAddUpToItsTotal() {
		String fewerRows = StockPageTexts.pages(List.of(StockPageTexts.row(STADTLAGER, "1 Zwirn", "Lagerzugriff Nilda"))).getFirst().replace("(Gesamt: 1)", "(Gesamt: 2)");
		pages = new StockPages(List.of(fewerRows), storagePages(GILDENLAGER), StockPageTexts.bank(10));

		tested.run();

		assertThat(readings.kept).isEmpty();
		assertThat(logger.errorMessages()).containsExactly(FAILED + " at the Stadtlager; no reading is kept.");
	}

	@Test
	void keepsNothingAndNamesTheGildenkasseWhenItsBalanceCannotBeRead() {
		pages = new StockPages(pages.stadtlager(), pages.gildenlager(), "Bankfach Gildenkasse Einstellungen\nCharakter 1098 Gold Gold");

		tested.run();

		assertThat(readings.kept).isEmpty();
		assertThat(logger.errorMessages()).containsExactly(FAILED + " at the Gildenkasse; no reading is kept.");
	}

	@Test
	void datesTheFailureByTheMomentItFailedAtNotByTheMomentTheReadingStartedAt() {
		loadTakes = Duration.ofMinutes(3);
		loadFailure = new StockReadFailure(StockPart.GILDENLAGER, Optional.empty());

		tested.run();

		assertThat(lastRunStatus.snapshot().lastStockReadingFailure()).contains(START.plus(loadTakes));
	}

	@Test
	void doesNotThrowWhenThePageSourceFailsInAnUnexpectedWayAndLogsTheFailureWithItsCause() {
		IllegalStateException unexpected = new IllegalStateException("something broke");
		loadFailure = unexpected;

		Throwable thrown = catchThrowable(tested::run);

		assertThat(thrown).isNull();
		assertThat(readings.kept).isEmpty();
		assertThat(logger.errorMessages()).containsExactly(FAILED + "; no reading is kept.");
		assertThat(logger.errorThrowables()).containsExactly(unexpected);
		assertThat(lastRunStatus.snapshot().lastStockReadingFailure()).contains(START);
	}

	@Test
	void doesNotThrowWhenTheReadingCannotBeKeptAndDatesTheFailure() {
		readings.refuse(new IllegalStateException("database is locked"));

		Throwable thrown = catchThrowable(tested::run);

		assertThat(thrown).isNull();
		assertThat(readings.kept).isEmpty();
		assertThat(logger.errorMessages()).containsExactly(FAILED + "; no reading is kept.");
		assertThat(lastRunStatus.snapshot().lastStockReadingFailure()).contains(START);
	}

	@Test
	void namesTheItemsOfTheKeptReadingTheCatalogDoesNotKnowEachOnceInGermanOrder() {
		pages = new StockPages(storagePages(STADTLAGER, "12 Eisenbarren", "1 Zunder", "1 Unobtainium (Plan)", "1 Marmorstein"),
				storagePages(GILDENLAGER, "3 Marmorstein", "1 Äpfelchen"), StockPageTexts.bank(0));

		tested.run();

		assertThat(lastRunStatus.snapshot().allUnknownItemNames()).containsExactly("Äpfelchen", "Marmorstein", "Unobtainium (Plan)", "Zunder");
	}

	@Test
	void namesNoItemTheCatalogKnowsAsAMagicallyNamedItemOrAsABlueprintOfAnItemItKnows() {
		pages = new StockPages(storagePages(STADTLAGER, "2 Streitaxt des Wegelagerers (100)", "1 Kristall-Schwert (Plan)"), storagePages(GILDENLAGER), StockPageTexts.bank(0));

		tested.run();

		assertThat(lastRunStatus.snapshot().allUnknownItemNames()).isEmpty();
	}

	@Test
	void replacesTheNamesOfTheEarlierReadingWithThoseOfTheReadingItKeeps() {
		pages = new StockPages(storagePages(STADTLAGER, "1 Marmorstein"), storagePages(GILDENLAGER), StockPageTexts.bank(0));
		tested.run();
		pages = new StockPages(storagePages(STADTLAGER, "12 Eisenbarren", "1 Zunder"), storagePages(GILDENLAGER), StockPageTexts.bank(0));

		tested.run();

		assertThat(lastRunStatus.snapshot().allUnknownItemNames()).containsExactly("Zunder");
	}

	@Test
	void namesTheUnknownItemsOfTheNewestKeptReadingWhenTheReadingFailsAndNothingWasNamedYet() {
		readings.kept.add(new StockReading(START_IN_MILLIS.minus(Duration.ofDays(1)), 0, List.of(holding(STADTLAGER, "Marmorstein", Optional.empty(), Optional.empty(), 1))));
		loadFailure = new StockReadFailure(StockPart.STADTLAGER, Optional.empty());

		tested.run();

		assertThat(lastRunStatus.snapshot().allUnknownItemNames()).containsExactly("Marmorstein");
	}

	@Test
	void doesNotThrowAndLeavesTheNamesAsTheyWereWhenTheNewestReadingCannotBeFetched() {
		pages = new StockPages(storagePages(STADTLAGER, "1 Marmorstein"), storagePages(GILDENLAGER), StockPageTexts.bank(0));
		tested.run();
		readings.refuseTheNewest(new IllegalStateException("database is locked"));

		Throwable thrown = catchThrowable(tested::run);

		assertThat(thrown).isNull();
		assertThat(logger.errorMessages()).containsExactly("Naming the unknown items of the guild's stock failed; the names stay as they were.");
		assertThat(lastRunStatus.snapshot().allUnknownItemNames()).containsExactly("Marmorstein");
	}

	private static List<String> miscounted(List<String> served) {
		return served.stream().map(page -> page.replace("Schwerter (0)", "Schwerter (1)")).toList();
	}

	private static List<String> storagePages(Storage storage, String... itemLines) {
		List<StockPageTexts.Entry> rows = new ArrayList<>();
		for (String itemLine : itemLines) {
			rows.add(StockPageTexts.row(storage, itemLine, "Lagerzugriff Nilda"));
		}
		return StockPageTexts.pages(rows);
	}

	private static StockHolding holding(Storage storage, String item, Optional<Integer> quality, Optional<String> variant, int quantity) {
		return new StockHolding(storage, item, quality, variant, quantity, Optional.of("Handwerksmaterial"));
	}

	private static final class KeptReadings implements StockReadings {
		private final List<StockReading> kept = new ArrayList<>();
		private RuntimeException refusal;
		private RuntimeException newestRefusal;

		void refuse(RuntimeException reason) {
			refusal = reason;
		}

		void refuseTheNewest(RuntimeException reason) {
			newestRefusal = reason;
		}

		@Override
		public void keep(StockReading reading) {
			if (refusal != null) {
				throw refusal;
			}
			kept.add(reading);
		}

		@Override
		public Optional<StockReading> newest() {
			if (newestRefusal != null) {
				throw newestRefusal;
			}
			return kept.stream().reduce((first, second) -> second);
		}

		@Override
		public Optional<StockReading> at(Instant readAt) {
			return kept.stream().filter(reading -> reading.readAt().equals(readAt)).findFirst();
		}

		@Override
		public List<Instant> moments() {
			return kept.stream().map(StockReading::readAt).toList();
		}

		@Override
		public Optional<StockCourse> courseOf(StockItem item) {
			return Optional.empty();
		}
	}

	private static final class SteppingClock extends Clock {
		private Instant now;

		private SteppingClock(Instant now) {
			this.now = now;
		}

		void passes(Duration duration) {
			now = now.plus(duration);
		}

		void setTo(Instant instant) {
			now = instant;
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}
	}
}
