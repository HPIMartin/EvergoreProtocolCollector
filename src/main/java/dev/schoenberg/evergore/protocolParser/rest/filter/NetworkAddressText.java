package dev.schoenberg.evergore.protocolParser.rest.filter;

import java.util.Arrays;
import java.util.Optional;
import java.util.StringJoiner;

final class NetworkAddressText {
	private static final int IPV4_PARTS = 4;
	private static final int IPV4_PART_MAX = 255;
	private static final int IPV4_PART_LENGTH = 3;
	private static final int IPV6_GROUPS = 8;
	private static final int IPV6_GROUP_LENGTH = 4;
	private static final int IPV6_NETWORK_GROUPS = 4;
	private static final String NETWORK_SUFFIX = "/64";
	private static final int HEX = 16;
	private static final int SHORTEST_COMPRESSED_RUN = 2;
	private static final int IPV4_MAPPED_MARK_GROUP = 5;
	private static final int IPV4_MAPPED_MARK = 0xffff;
	private static final String GROUP_SEPARATOR = ":";
	private static final String COMPRESSION = "::";

	private NetworkAddressText() {}

	static Optional<String> canonical(String text) {
		return text.contains(GROUP_SEPARATOR) ? canonicalIPv6(text) : canonicalIPv4(text);
	}

	static Optional<String> networkOfIPv6(String text) {
		return ipv6Groups(text).filter(groups -> !isIPv4Mapped(groups)).map(groups -> written(withoutTheHostPart(groups)) + NETWORK_SUFFIX);
	}

	private static int[] withoutTheHostPart(int[] groups) {
		int[] network = new int[IPV6_GROUPS];
		System.arraycopy(groups, 0, network, 0, IPV6_NETWORK_GROUPS);
		return network;
	}

	private static Optional<String> canonicalIPv4(String text) {
		String[] parts = text.split("\\.", -1);
		if (parts.length != IPV4_PARTS) {
			return Optional.empty();
		}
		for (String part : parts) {
			if (!isDecimalPart(part)) {
				return Optional.empty();
			}
		}
		return Optional.of(text);
	}

	private static boolean isDecimalPart(String part) {
		boolean noLeadingZero = part.length() == 1 || !part.startsWith("0");
		return !part.isEmpty() && part.length() <= IPV4_PART_LENGTH && noLeadingZero && part.chars().allMatch(NetworkAddressText::isAsciiDigit)
				&& Integer.parseInt(part) <= IPV4_PART_MAX;
	}

	private static Optional<String> canonicalIPv6(String text) {
		return ipv6Groups(text).filter(groups -> !isIPv4Mapped(groups)).map(NetworkAddressText::written);
	}

	private static Optional<int[]> ipv6Groups(String text) {
		int compression = text.indexOf(COMPRESSION);
		if (compression < 0) {
			return groupsOf(text).filter(groups -> groups.length == IPV6_GROUPS);
		}
		Optional<int[]> head = groupsOf(text.substring(0, compression));
		Optional<int[]> tail = groupsOf(text.substring(compression + COMPRESSION.length()));
		if (head.isEmpty() || tail.isEmpty() || head.get().length + tail.get().length >= IPV6_GROUPS) {
			return Optional.empty();
		}
		int[] groups = new int[IPV6_GROUPS];
		System.arraycopy(head.get(), 0, groups, 0, head.get().length);
		System.arraycopy(tail.get(), 0, groups, IPV6_GROUPS - tail.get().length, tail.get().length);
		return Optional.of(groups);
	}

	private static boolean isIPv4Mapped(int[] groups) {
		return Arrays.stream(groups, 0, IPV4_MAPPED_MARK_GROUP).allMatch(group -> group == 0) && groups[IPV4_MAPPED_MARK_GROUP] == IPV4_MAPPED_MARK;
	}

	private static Optional<int[]> groupsOf(String text) {
		if (text.isEmpty()) {
			return Optional.of(new int[0]);
		}
		String[] parts = text.split(GROUP_SEPARATOR, -1);
		int[] groups = new int[parts.length];
		for (int index = 0; index < parts.length; index++) {
			if (!isHexGroup(parts[index])) {
				return Optional.empty();
			}
			groups[index] = Integer.parseInt(parts[index], HEX);
		}
		return Optional.of(groups);
	}

	private static boolean isHexGroup(String group) {
		return !group.isEmpty() && group.length() <= IPV6_GROUP_LENGTH && group.chars().allMatch(NetworkAddressText::isAsciiHexDigit);
	}

	private static boolean isAsciiDigit(int character) {
		return character >= '0' && character <= '9';
	}

	private static boolean isAsciiHexDigit(int character) {
		return isAsciiDigit(character) || character >= 'a' && character <= 'f' || character >= 'A' && character <= 'F';
	}

	private static String written(int[] groups) {
		int runStart = -1;
		int runLength = 0;
		for (int start = 0; start < groups.length; start++) {
			int length = 0;
			while (start + length < groups.length && groups[start + length] == 0) {
				length++;
			}
			if (length > runLength) {
				runStart = start;
				runLength = length;
			}
		}
		if (runLength < SHORTEST_COMPRESSED_RUN) {
			return joined(groups, 0, groups.length);
		}
		return joined(groups, 0, runStart) + COMPRESSION + joined(groups, runStart + runLength, groups.length);
	}

	private static String joined(int[] groups, int from, int to) {
		StringJoiner joiner = new StringJoiner(GROUP_SEPARATOR);
		for (int index = from; index < to; index++) {
			joiner.add(Integer.toHexString(groups[index]));
		}
		return joiner.toString();
	}
}
