package dev.schoenberg.evergore.protocolParser.acceptance.world;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static dev.schoenberg.evergore.protocolParser.acceptance.browser.LedgerName.BANK;
import static dev.schoenberg.evergore.protocolParser.acceptance.browser.LedgerName.STORAGE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class LedgerFaultsTest {
	private final LedgerFaults tested = new LedgerFaults();
	private final StoredRows stored = new StoredRows();
	private final KeptList keptList = new KeptList();

	@Test
	void refusesTheWriteOfALedgerThatCannotBeSavedWhileCollecting() {
		tested.refuseToSave(BANK);
		Ledger ledger = tested.guardLedger(BANK, Ledger.class, stored);

		Throwable refusal = tested.duringCollection(() -> catchThrowable(() -> ledger.add(List.of("row"))));

		assertThat(refusal).isInstanceOf(IllegalStateException.class).hasMessage("The acceptance scenario made this call fail: add");
		assertThat(stored.rows).isEmpty();
	}

	@Test
	void knowsItIsCollectingWithinACollection() {
		boolean collecting = tested.duringCollection(tested::collecting);

		assertThat(collecting).isTrue();
	}

	@Test
	void knowsItIsNotCollectingOutsideACollection() {
		boolean collecting = tested.collecting();

		assertThat(collecting).isFalse();
	}

	@Test
	void letsTheWriteThroughOutsideACollection() {
		tested.refuseToSave(BANK);
		Ledger ledger = tested.guardLedger(BANK, Ledger.class, stored);

		ledger.add(List.of("row"));

		assertThat(stored.rows).containsExactly("row");
	}

	@Test
	void letsTheWriteOfTheOtherLedgerThrough() {
		tested.refuseToSave(BANK);
		Ledger ledger = tested.guardLedger(STORAGE, Ledger.class, stored);

		tested.duringCollection(() -> {
			ledger.add(List.of("row"));
			return null;
		});

		assertThat(stored.rows).containsExactly("row");
	}

	@Test
	void letsAnEmptyBatchThroughSinceItWritesNothing() {
		tested.refuseToSave(BANK);
		Ledger ledger = tested.guardLedger(BANK, Ledger.class, stored);

		Throwable refusal = tested.duringCollection(() -> catchThrowable(() -> ledger.add(List.of())));

		assertThat(refusal).isNull();
	}

	@Test
	void letsAReadThroughWhileCollecting() {
		tested.refuseToSave(BANK);
		stored.rows.add("row");
		Ledger ledger = tested.guardLedger(BANK, Ledger.class, stored);

		List<String> read = tested.duringCollection(ledger::all);

		assertThat(read).containsExactly("row");
	}

	@Test
	void refusesTheWritesOfTheListOfTheLastCollectionsWhereItCannotBeSaved() {
		tested.refuseToSaveTheCollectionList();
		History history = tested.guardCollectionHistory(History.class, keptList);

		Throwable keeping = catchThrowable(() -> history.keep("collection"));
		Throwable withdrawing = catchThrowable(() -> history.withdraw("collection"));

		assertThat(keeping).isInstanceOf(IllegalStateException.class).hasMessage("The acceptance scenario made this call fail: keep");
		assertThat(withdrawing).isInstanceOf(IllegalStateException.class).hasMessage("The acceptance scenario made this call fail: withdraw");
		assertThat(keptList.kept).isEmpty();
	}

	@Test
	void letsTheReadsOfTheListThroughWhereItCannotBeSaved() {
		keptList.kept.add("collection");
		tested.refuseToSaveTheCollectionList();
		History history = tested.guardCollectionHistory(History.class, keptList);

		List<String> read = history.newest();

		assertThat(read).containsExactly("collection");
	}

	@Test
	void letsTheWritesOfTheListThroughWhereItCanBeSaved() {
		History history = tested.guardCollectionHistory(History.class, keptList);

		history.keep("collection");

		assertThat(keptList.kept).containsExactly("collection");
	}

	private interface History {
		void keep(String collection);

		void withdraw(String collection);

		List<String> newest();
	}

	private static class KeptList implements History {
		private final List<String> kept = new ArrayList<>();

		@Override
		public void keep(String collection) {
			kept.add(collection);
		}

		@Override
		public void withdraw(String collection) {
			kept.remove(collection);
		}

		@Override
		public List<String> newest() {
			return kept;
		}
	}

	private interface Ledger {
		void add(List<String> rows);

		List<String> all();
	}

	private static class StoredRows implements Ledger {
		private final List<String> rows = new ArrayList<>();

		@Override
		public void add(List<String> newRows) {
			rows.addAll(newRows);
		}

		@Override
		public List<String> all() {
			return rows;
		}
	}
}
