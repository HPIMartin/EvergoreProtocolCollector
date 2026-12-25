package dev.schoenberg.evergore.protocolParser;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

import jakarta.inject.Inject;

import io.micronaut.context.annotation.Property;
import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.scheduling.DefaultTaskExceptionHandler;
import io.micronaut.test.annotation.MockBean;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import kong.unirest.json.JSONArray;
import kong.unirest.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.DatabaseMigration;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.domain.EvergoreItem;
import dev.schoenberg.evergore.protocolParser.domain.ExactGold;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getBankPlacement;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getBankWithdrawal;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageCraftSubsidy;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageDonation;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStoragePlacement;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageWithdrawal;
import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static dev.schoenberg.evergore.protocolParser.rest.controller.api.PageRequest.MAX_SIZE;
import static io.micronaut.http.HttpStatus.OK;
import static java.util.Arrays.stream;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@EnabledIfSystemProperty(named = "prodSnapshot.check", matches = "true", disabledReason = "on-demand: run with -DprodSnapshot.check=true and a local production snapshot")
@MicronautTest
@Property(name = "evergore.collector.initial-delay", value = "0s")
class ProductionSnapshotRecomputeCheck {
	private static final Path SNAPSHOT = Paths.get(System.getProperty("prodSnapshot.file", "temp.sqlite"));
	private static final long FOUR_FIGURES_ROUNDED_BY_HALF_A_GOLD_EACH = 2;
	private static final Path WORKING_DB = Paths.get("build/tmp/prodSnapshot/temp.sqlite");

	private static StoredMetaSums sumsBeforeRecompute = new StoredMetaSums(Map.of());

	static {
		silentThrow(() -> {
			if (!Files.exists(SNAPSHOT)) {
				return;
			}
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			Files.copy(SNAPSHOT, WORKING_DB);
			new DatabaseMigration(new SnapshotConfiguration(), new LoggerSpy()).migrate();
			sumsBeforeRecompute = StoredMetaSums.readFrom(WORKING_DB);
		});
	}

	private @Inject EmbeddedServer server;
	private @Inject BootSignalRecorder signals;

	@BeforeEach
	void setup() {
		Unirest.config().verifySsl(false);
		Unirest.config().defaultBaseUrl("http://localhost:" + server.getPort());
		signals.awaitCollection();
	}

	@Test
	void recomputesTheProductionSnapshotAndKeepsServingTheSummaries() {
		HttpResponse<String> response = Unirest.get("/api/v1/avatars?size=" + MAX_SIZE).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(OK.getCode());
		JSONObject summaries = new JSONObject(response.getBody());
		assertThat(summaries.getLong("totalCount")).isPositive();
		assertThat(summaries.getJSONArray("items").length()).as("the artifact must carry every avatar, not a first page of them").isEqualTo(summaries.getInt("totalCount"));

		write("overview-after-recompute.json", response.getBody());
	}

	@Test
	void everyRowAndTheGuildTotalReconcileTheFourFiguresTheHeaderStates() {
		JSONObject summaries = new JSONObject(Unirest.get("/api/v1/avatars?size=" + MAX_SIZE).header("Cookie", LoginCookie.headerFor(server)).asString().getBody());
		JSONArray rows = summaries.getJSONArray("items");

		assertThat(rows.length()).as("a snapshot with no avatar would make the reconciliation vacuous").isPositive();
		for (int index = 0; index < rows.length(); index++) {
			JSONObject row = rows.getJSONObject(index);
			assertReconciles(row, storageValueWorkedOutFrom(row), row.getString("avatar"));
		}
		JSONObject totals = summaries.getJSONObject("totals");
		assertReconciles(totals, totals.getLong("storageValue"), "the guild total");
	}

	private static long storageValueWorkedOutFrom(JSONObject row) {
		return row.getLong("storageDeposited") + row.getLong("donation") - row.getLong("craftSubsidy") - row.getLong("storageWithdrawn");
	}

	private static void assertReconciles(JSONObject figures, long storageValue, String who) {
		long bank = figures.getLong("bankDeposited") - figures.getLong("bankWithdrawn");
		long donation = figures.getLong("donation");
		long craftSubsidy = figures.getLong("craftSubsidy");

		assertThat(bank + storageValue - donation + craftSubsidy)
				.as("the four figures must reconcile with the served net of %s", who)
				.isCloseTo(figures.getLong("net"), within(FOUR_FIGURES_ROUNDED_BY_HALF_A_GOLD_EACH));
	}

	@Test
	void servesEveryFigureAsItsRecomputedExactValueRoundedOnceHalvesAwayFromZero() {
		JSONObject summaries = new JSONObject(Unirest.get("/api/v1/avatars?size=" + MAX_SIZE).header("Cookie", LoginCookie.headerFor(server)).asString().getBody());
		JSONArray rows = summaries.getJSONArray("items");
		StoredMetaSums recomputed = StoredMetaSums.readFrom(WORKING_DB);
		ExactFigures guild = ExactFigures.NOTHING;

		assertThat(signals.exceptionOccurred()).as("a failed recompute would leave the snapshot's own sums to be compared with themselves").isFalse();
		assertThat(recomputed.values()).as("no recomputed sum at all would compare zeros with zeros").isNotEmpty();
		assertThat(rows.length()).as("a snapshot with no avatar would make the comparison vacuous").isPositive();
		for (int index = 0; index < rows.length(); index++) {
			JSONObject row = rows.getJSONObject(index);
			ExactFigures exact = ExactFigures.of(recomputed, row.getString("avatar"));
			assertServesTheRoundedExactFigures(row, exact, row.getString("avatar"));
			guild = guild.plus(exact);
		}
		JSONObject totals = summaries.getJSONObject("totals");
		assertServesTheRoundedExactFigures(totals, guild, "the guild total");
		assertThat(totals.getLong("storageValue")).as("the guild's storage value, its exact value rounded once").isEqualTo(roundedOnce(guild.storageValue()));
	}

	private static void assertServesTheRoundedExactFigures(JSONObject served, ExactFigures exact, String who) {
		assertThat(List
				.of(served.getLong("storageDeposited"), served.getLong("storageWithdrawn"), served.getLong("net"), served.getLong("donation"), served.getLong("craftSubsidy"),
						served.getLong("balance")))
				.as("the figures of %s, each its exact value rounded once", who)
				.containsExactly(roundedOnce(exact.storageDeposited()), roundedOnce(exact.storageWithdrawn()), roundedOnce(exact.net()), roundedOnce(exact.donation()),
						roundedOnce(exact.craftSubsidy()), roundedOnce(exact.balance()));
	}

	private static long roundedOnce(ExactGold exact) {
		return inGold(exact).setScale(0, RoundingMode.HALF_UP).longValueExact();
	}

	private static BigDecimal inGold(ExactGold exact) {
		return BigDecimal.valueOf(exact.thousandths(), 3);
	}

	private record ExactFigures(ExactGold bank, ExactGold storageDeposited, ExactGold storageWithdrawn, ExactGold donation, ExactGold craftSubsidy) {
		static final ExactFigures NOTHING = new ExactFigures(ExactGold.NOTHING, ExactGold.NOTHING, ExactGold.NOTHING, ExactGold.NOTHING, ExactGold.NOTHING);

		static ExactFigures of(StoredMetaSums recomputed, String avatar) {
			return new ExactFigures(ExactGold.ofWholeGold(storedOr(0L, recomputed, getBankPlacement(avatar)) - storedOr(0L, recomputed, getBankWithdrawal(avatar))),
					storedOr(ExactGold.NOTHING, recomputed, getStoragePlacement(avatar)), storedOr(ExactGold.NOTHING, recomputed, getStorageWithdrawal(avatar)),
					storedOr(ExactGold.NOTHING, recomputed, getStorageDonation(avatar)), storedOr(ExactGold.NOTHING, recomputed, getStorageCraftSubsidy(avatar)));
		}

		ExactFigures plus(ExactFigures other) {
			return new ExactFigures(bank.plus(other.bank), storageDeposited.plus(other.storageDeposited), storageWithdrawn.plus(other.storageWithdrawn),
					donation.plus(other.donation), craftSubsidy.plus(other.craftSubsidy));
		}

		ExactGold net() {
			return bank.plus(storageDeposited).minus(storageWithdrawn);
		}

		ExactGold balance() {
			return net().plus(donation).minus(craftSubsidy);
		}

		ExactGold storageValue() {
			return storageDeposited.plus(donation).minus(craftSubsidy).minus(storageWithdrawn);
		}

		private static <T> T storedOr(T nothing, StoredMetaSums recomputed, MetaInformationKey<T> key) {
			String raw = recomputed.values().get(key.id);
			return raw == null ? nothing : key.deserialize(raw);
		}
	}

	@Test
	void holdsEveryStoredMetaSumAgainstTheOneRecomputedFromTheSameRows() {
		assertThat(SNAPSHOT).as("the opt-in was given but no snapshot is there to measure").exists();

		MetaSumComparison comparison = new MetaSumComparison(sumsBeforeRecompute, StoredMetaSums.readFrom(WORKING_DB));

		write("metaSums-stored-vs-recomputed.tsv", comparison.asReport());

		assertThat(sumsBeforeRecompute.values()).as("a snapshot with no stored sums would make any diff vacuously empty").isNotEmpty();
		assertThat(comparison.comparedKeyCount())
				.as("every stored key must be held against a recomputed one, or the diff is measuring a failed read")
				.isEqualTo(sumsBeforeRecompute.values().size());
		assertThat(comparison.keysTheRecomputeNoLongerHolds()).as("the recompute must not drop a key it found stored").isEmpty();
	}

	@Test
	void exportsTheValuationCatalogAndKeepsItemNamesUnique() {
		StringBuilder catalog = new StringBuilder();
		for (EvergoreItem item : EvergoreItem.values()) {
			catalog
					.append(String.join(" | ", item.allNames()))
					.append('\t')
					.append(inGold(item.getStorageValue()))
					.append('\t')
					.append(inGold(item.getWithdrawalValue()))
					.append('\n');
		}
		write("itemCatalog.tsv", catalog.toString());

		List<String> ingameNames = stream(EvergoreItem.values()).flatMap(item -> item.allNames().stream()).toList();

		assertThat(ingameNames).doesNotHaveDuplicates();
	}

	private void write(String fileName, String content) {
		silentThrow(() -> {
			Files.createDirectories(WORKING_DB.getParent());
			Files.writeString(WORKING_DB.getParent().resolve(fileName), content);
		});
	}

	@MockBean(Configuration.class)
	Configuration configurationMock() {
		return new SnapshotConfiguration();
	}

	public static class SnapshotConfiguration extends Configuration {
		@Override
		public String getDatabasePath() {
			return WORKING_DB.toString();
		}
	}

	@MockBean(EvergoreDataExtractor.class)
	StubbedExtractor stubbedExtractor() {
		return new StubbedExtractor();
	}

	public static class StubbedExtractor extends EvergoreDataExtractor {
		public StubbedExtractor() {
			super(null, null, null, null, null, null, null);
		}

		@Override
		public MovementsAdded loadData() {
			return new MovementsAdded(0, 0);
		}
	}

	@MockBean(PreDatabaseConnectionHook.class)
	PreDatabaseConnectionHook databaseHook() {
		return new NoOpPreDatabaseConnectionHook();
	}

	public static class NoOpPreDatabaseConnectionHook implements PreDatabaseConnectionHook {
		@Override
		public void run() {}
	}

	@MockBean(PostCollectionHook.class)
	PostCollectionHook collectionHook(BootSignalRecorder recorder) {
		return new CollectionFinishedHook(recorder);
	}

	public static class CollectionFinishedHook implements PostCollectionHook {
		private final BootSignalRecorder signals;

		public CollectionFinishedHook(BootSignalRecorder signals) {
			this.signals = signals;
		}

		@Override
		public void run() {
			signals.recordCollectionFinished();
		}
	}

	@MockBean(DefaultTaskExceptionHandler.class)
	DefaultTaskExceptionHandler exceptionHandler(BootSignalRecorder recorder) {
		return new TestTaskExceptionHandler(recorder);
	}

	public static class TestTaskExceptionHandler extends DefaultTaskExceptionHandler {
		private final BootSignalRecorder signals;

		public TestTaskExceptionHandler(BootSignalRecorder signals) {
			this.signals = signals;
		}

		@Override
		public void handle(Object bean, Throwable throwable) {
			signals.recordException();
		}
	}
}
