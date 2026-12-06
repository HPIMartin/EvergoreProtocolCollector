package dev.schoenberg.evergore.protocolParser.acceptance.operator;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public record KeptLogin(String value, List<String> marks) {
	private static final String SET_COOKIE = "Set-Cookie";
	private static final String HTTPS_ONLY = "Secure";

	public static KeptLogin in(Answer answer) {
		List<String> cookies = answer.headersNamed(SET_COOKIE);
		assertThat(cookies).as("the cookies the service set, it answered " + answer.status() + ": " + answer.body()).hasSize(1);
		String[] parts = cookies.getFirst().split(";");
		String pair = parts[0].trim();
		assertThat(pair).startsWith(LoginRequests.SESSION_COOKIE + "=");
		return new KeptLogin(pair.substring(LoginRequests.SESSION_COOKIE.length() + 1), Arrays.stream(parts).skip(1).map(String::trim).toList());
	}

	public boolean isMarkedForHttpsOnly() {
		return marks.stream().anyMatch(HTTPS_ONLY::equalsIgnoreCase);
	}

	public List<String> marksApartFromHttpsOnly() {
		return marks.stream().filter(mark -> !HTTPS_ONLY.equalsIgnoreCase(mark)).toList();
	}
}
