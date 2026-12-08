package dev.schoenberg.evergore.protocolParser.dataExtraction;

import java.util.ArrayList;
import java.util.List;

public class RecordingGameSession implements GameSession {
	private final List<String> pagesAsked = new ArrayList<>();
	private boolean usable = true;
	private int closed;
	private RuntimeException closeFailure;
	private RuntimeException readFailure;

	public RecordingGameSession unusable() {
		usable = false;
		return this;
	}

	public RecordingGameSession failingToClose(RuntimeException failure) {
		closeFailure = failure;
		return this;
	}

	public RecordingGameSession failingToRead(RuntimeException failure) {
		readFailure = failure;
		return this;
	}

	public List<String> pagesAsked() {
		return pagesAsked;
	}

	public int closed() {
		return closed;
	}

	@Override
	public String pageText(String page) {
		pagesAsked.add(page);
		if (readFailure != null) {
			throw readFailure;
		}
		return "";
	}

	@Override
	public boolean usable() {
		return usable;
	}

	@Override
	public void close() {
		closed++;
		if (closeFailure != null) {
			throw closeFailure;
		}
	}
}
