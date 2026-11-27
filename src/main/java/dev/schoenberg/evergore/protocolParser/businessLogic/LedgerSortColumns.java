package dev.schoenberg.evergore.protocolParser.businessLogic;

import java.util.Map;

import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankSortKey;
import dev.schoenberg.evergore.protocolParser.businessLogic.base.SortDirection;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageSortKey;

public final class LedgerSortColumns {
	public static final String TIMESTAMP = "timestamp";
	private static final String ASCENDING = "ascending";
	public static final String DESCENDING = "descending";

	private static final String AVATAR = "avatar";
	private static final String TRANSFER_TYPE = "transferType";

	public static final Map<String, BankSortKey> BANK = Map
			.of(TIMESTAMP, BankSortKey.TIMESTAMP, AVATAR, BankSortKey.AVATAR, "amount", BankSortKey.AMOUNT, TRANSFER_TYPE, BankSortKey.TRANSFER_TYPE);
	public static final Map<String, StorageSortKey> STORAGE = Map
			.of(TIMESTAMP, StorageSortKey.TIMESTAMP, AVATAR, StorageSortKey.AVATAR, "quantity", StorageSortKey.QUANTITY, "name", StorageSortKey.NAME, "quality",
					StorageSortKey.QUALITY, TRANSFER_TYPE, StorageSortKey.TRANSFER_TYPE);
	public static final Map<String, SortDirection> DIRECTIONS = Map.of(ASCENDING, SortDirection.ASCENDING, DESCENDING, SortDirection.DESCENDING);

	private LedgerSortColumns() {}
}
