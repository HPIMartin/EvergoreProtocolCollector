package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.util.Map;

import io.micronaut.http.exceptions.HttpStatusException;

import dev.schoenberg.evergore.protocolParser.businessLogic.LedgerSortColumns;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankSortKey;
import dev.schoenberg.evergore.protocolParser.businessLogic.base.LedgerSort;
import dev.schoenberg.evergore.protocolParser.businessLogic.base.SortDirection;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageSortKey;

import static io.micronaut.http.HttpStatus.BAD_REQUEST;

public final class SortRequest {
	public static final String SORT = "sort";
	public static final String DIRECTION = "direction";
	public static final String DEFAULT_SORT = LedgerSortColumns.TIMESTAMP;
	public static final String DEFAULT_DIRECTION = LedgerSortColumns.DESCENDING;

	private SortRequest() {}

	public static LedgerSort<BankSortKey> bankSortOf(String column, String direction) {
		return sortOf(LedgerSortColumns.BANK, column, direction);
	}

	public static LedgerSort<StorageSortKey> storageSortOf(String column, String direction) {
		return sortOf(LedgerSortColumns.STORAGE, column, direction);
	}

	private static <K> LedgerSort<K> sortOf(Map<String, K> columns, String column, String direction) {
		K key = columns.get(column);
		SortDirection order = LedgerSortColumns.DIRECTIONS.get(direction);
		if (key == null || order == null) {
			throw new HttpStatusException(BAD_REQUEST, "This ledger cannot be sorted that way");
		}
		return new LedgerSort<>(key, order);
	}
}
