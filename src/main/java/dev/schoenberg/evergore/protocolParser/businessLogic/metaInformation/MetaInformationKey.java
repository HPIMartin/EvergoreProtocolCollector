package dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation;

import java.time.Instant;

import dev.schoenberg.evergore.protocolParser.domain.ExactGold;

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
		return new LongKey("bank_withdrawal_" + avatar);
	}

	public static MetaInformationKey<ExactGold> getStoragePlacement(String avatar) {
		return new ExactGoldKey("storage_placement_" + avatar);
	}

	public static MetaInformationKey<ExactGold> getStorageWithdrawal(String avatar) {
		return new ExactGoldKey("storage_withdrawal_" + avatar);
	}

	public static MetaInformationKey<ExactGold> getStorageDonation(String avatar) {
		return new ExactGoldKey("storage_donation_" + avatar);
	}

	public static MetaInformationKey<ExactGold> getStorageCraftSubsidy(String avatar) {
		return new ExactGoldKey("storage_craft_subsidy_" + avatar);
	}

	public static MetaInformationKey<Long> getHuntDays(String avatar) {
		return new LongKey("hunt_days_" + avatar);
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

	private static class ExactGoldKey extends MetaInformationKey<ExactGold> {
		private ExactGoldKey(String id) {
			super(id);
		}

		@Override
		public String serialize(ExactGold value) {
			return valueOf(value.thousandths());
		}

		@Override
		public ExactGold deserialize(String raw) {
			return new ExactGold(parseLong(raw));
		}
	}
}
