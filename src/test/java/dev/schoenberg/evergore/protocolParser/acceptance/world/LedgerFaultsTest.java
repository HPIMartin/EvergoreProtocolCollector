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

	@Test
	void refusesTheWriteOfALedgerThatCannotBeSavedWhileCollecting() {
		tested.refuseToSave(BANK);
		Ledger ledger = tested.guardLedger(BANK, Ledger.class, stored);

		Throwable refusal = tested.duringCollection(() -> catchThrowable(() -> ledger.add(List.of("row"))));

		assertThat(refusal).isInstanceOf(IllegalStateException.class).hasMessage("The acceptance scenario made this call fail: add");
		assertThat(stored.rows).isEmpty();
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
