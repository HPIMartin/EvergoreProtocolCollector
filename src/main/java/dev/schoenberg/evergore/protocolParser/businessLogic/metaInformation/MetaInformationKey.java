package dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation;

import java.time.Instant;

import static java.lang.Double.parseDouble;
import static java.lang.Long.parseLong;
import static java.lang.String.valueOf;
import static java.time.Instant.ofEpochMilli;

public abstract class MetaInformationKey<T> {
	private static final InstantKey LAST_UPDATED_AT = new InstantKey("last_updated_at");
	private static final InstantKey LEGACY_MOVEMENTS_UNTIL = new InstantKey("legacy_movements_until");

	public final String id;

	protected MetaInformationKey(String id) {
		this.id = id;
	}

	public abstract String serialize(T value);

	public abstract T deserialize(String raw);

	public static MetaInformationKey<Instant> getLastUpdatedAtKey() {
		return LAST_UPDATED_AT;
	}

	public static MetaInformationKey<Instant> getLegacyMovementsUntil() {
		return LEGACY_MOVEMENTS_UNTIL;
	}

	public static MetaInformationKey<Long> getBankPlacement(String avatar) {
		return new LongKey("bank_placement_" + avatar);
	}

	public static MetaInformationKey<Long> getBankWithdrawal(String avatar) {
		return new LongKey("bank_withdrawl_" + avatar);
	}

	public static MetaInformationKey<Double> getStoragePlacement(String avatar) {
		return new DoubleKey("storage_placement_" + avatar);
	}

	public static MetaInformationKey<Double> getStorageWithdrawal(String avatar) {
		return new DoubleKey("storage_withdrawl_" + avatar);
	}

	public static MetaInformationKey<Double> getStorageDonation(String avatar) {
		return new DoubleKey("storage_donation_" + avatar);
	}

	public static MetaInformationKey<Double> getStorageCraftSubsidy(String avatar) {
		return new DoubleKey("storage_craft_subsidy_" + avatar);
	}

	public static MetaInformationKey<Instant> getSumsRecomputedAt(String avatar) {
		return new InstantKey("sums_recomputed_at_" + avatar);
	}

	private static class InstantKey extends MetaInformationKey<Instant> {
		private InstantKey(String id) {
			super(id);
		}

		@Override
		public String serialize(Instant value) {
			return valueOf(value.toEpochMilli());
		}

		@Override
		public Instant deserialize(String raw) {
			return ofEpochMilli(parseLong(raw));
		}
	}

	private static class LongKey extends MetaInformationKey<Long> {
		private LongKey(String id) {
			super(id);
		}

		@Override
		public String serialize(Long value) {
			return valueOf(value);
		}

		@Override
		public Long deserialize(String raw) {
			return parseLong(raw);
		}
	}

	private static class DoubleKey extends MetaInformationKey<Double> {
		private DoubleKey(String id) {
			super(id);
		}

		@Override
		public String serialize(Double value) {
			return valueOf(value);
		}

		@Override
		public Double deserialize(String raw) {
			return parseDouble(raw);
		}
	}
}
