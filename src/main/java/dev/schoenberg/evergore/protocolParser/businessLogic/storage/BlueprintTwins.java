package dev.schoenberg.evergore.protocolParser.businessLogic.storage;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import dev.schoenberg.evergore.protocolParser.businessLogic.base.TransferType;
import dev.schoenberg.evergore.protocolParser.domain.BlueprintMark;

public final class BlueprintTwins {
	private BlueprintTwins() {}

	public static <T> List<T> counting(List<T> stored, Function<T, StorageEntry> entryOf, List<StorageEntry> shown, Instant legacyUntil) {
		Map<Twin, Long> storedUnderTheMark = occurrencesUnderTheMark(stored.stream().map(entryOf).toList());
		Map<Twin, Long> shownUnderTheMark = occurrencesUnderTheMark(shown);
		Map<Twin, Integer> cutRowsSeen = new HashMap<>();
		List<T> counting = new ArrayList<>();
		for (T row : stored) {
			StorageEntry entry = entryOf.apply(row);
			if (BlueprintMark.isMarked(entry.name()) || entry.timeStamp().isAfter(legacyUntil)) {
				counting.add(row);
				continue;
			}
			Twin twin = Twin.of(entry);
			int pairedWith = cutRowsSeen.merge(twin, 1, Integer::sum) - 1;
			boolean hasStoredTwin = pairedWith < storedUnderTheMark.getOrDefault(twin, 0L);
			boolean twinIsShown = pairedWith < shownUnderTheMark.getOrDefault(twin, 0L);
			if (!hasStoredTwin || twinIsShown) {
				counting.add(row);
			}
		}
		return counting;
	}

	private static Map<Twin, Long> occurrencesUnderTheMark(List<StorageEntry> entries) {
		return entries.stream().filter(entry -> BlueprintMark.isMarked(entry.name())).collect(Collectors.groupingBy(Twin::of, Collectors.counting()));
	}

	private record Twin(Instant timeStamp, String avatar, int quantity, int quality, TransferType type, String cutName) {
		static Twin of(StorageEntry entry) {
			return new Twin(entry.timeStamp(), entry.avatar(), entry.quantity(), entry.quality(), entry.type(), BlueprintMark.withoutMark(entry.name()));
		}
	}
}
