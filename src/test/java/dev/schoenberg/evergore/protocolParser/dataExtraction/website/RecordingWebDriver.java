package dev.schoenberg.evergore.protocolParser.dataExtraction.website;

import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.openqa.selenium.By;
import org.openqa.selenium.Capabilities;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.HasCapabilities;
import org.openqa.selenium.ImmutableCapabilities;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.Point;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;

final class RecordingWebDriver implements WebDriver, HasCapabilities {
	private final Map<By, String> clickTargets = new HashMap<>();
	private final Map<By, List<String>> sentKeys = new HashMap<>();
	private final List<By> clickOrder = new ArrayList<>();
	private final Set<By> absentLocators = new HashSet<>();
	private final Map<String, String> pageTexts = new HashMap<>();
	private final Set<String> neverLoading = new HashSet<>();
	private final Map<String, String> redirects = new HashMap<>();
	private final List<String> navigatedUrls = new ArrayList<>();
	private Capabilities capabilities = new ImmutableCapabilities();
	private Runnable onQuit = () -> {};
	private RuntimeException navigateFailure;
	private RuntimeException quitFailure;
	private RuntimeException currentUrlFailure;
	private String currentUrl = "";
	private boolean quitCalled;
	private boolean navigating = true;

	void navigateOnClick(By locator, String target) {
		clickTargets.put(locator, target);
	}

	void stopNavigating() {
		clickTargets.clear();
		navigating = false;
	}

	List<String> keysSentTo(By locator) {
		return sentKeys.getOrDefault(locator, List.of());
	}

	List<By> clickOrder() {
		return List.copyOf(clickOrder);
	}

	void withoutElementsMatching(By locator) {
		absentLocators.add(locator);
	}

	void failOnNavigate(RuntimeException failure) {
		navigateFailure = failure;
	}

	void runAs(ProcessHandle browser) {
		capabilities = new ImmutableCapabilities("moz:processID", browser.pid());
	}

	void onQuit(Runnable ending) {
		onQuit = ending;
	}

	@Override
	public Capabilities getCapabilities() {
		return capabilities;
	}

	void failOnQuit(RuntimeException failure) {
		quitFailure = failure;
	}

	void failOnCurrentUrl(RuntimeException failure) {
		currentUrlFailure = failure;
	}

	void serve(String url, String text) {
		pageTexts.put(url, text);
	}

	void neverLoad(String url) {
		neverLoading.add(url);
	}

	void redirect(String url, String landedOn) {
		redirects.put(url, landedOn);
	}

	void answerWithTheRecordedLoginPage(String url) {
		RecordedSignedOutPage signedOut = RecordedSignedOutPage.read();
		answerWithTheRecordedLoginPageAt(url, signedOut.address());
	}

	void answerWithTheRecordedLoginPageAt(String url, String landedOn) {
		redirect(url, landedOn);
		serve(landedOn, RecordedSignedOutPage.read().text());
	}

	List<String> navigatedUrls() {
		return List.copyOf(navigatedUrls);
	}

	boolean quitCalled() {
		return quitCalled;
	}

	@Override
	public void quit() {
		quitCalled = true;
		onQuit.run();
		if (quitFailure != null) {
			throw quitFailure;
		}
	}

	@Override
	public String getCurrentUrl() {
		if (currentUrlFailure != null) {
			throw currentUrlFailure;
		}
		return currentUrl;
	}

	@Override
	public WebElement findElement(By by) {
		if (absentLocators.contains(by)) {
			throw new NoSuchElementException("no element for " + by);
		}
		return new StubWebElement(by, this);
	}

	private String textOfTheBody(By locator) {
		return By.tagName("body").equals(locator) ? pageTexts.getOrDefault(currentUrl, "") : "";
	}

	private void clicked(By locator) {
		clickOrder.add(locator);
		String target = clickTargets.get(locator);
		if (target != null) {
			currentUrl = target;
		}
	}

	private void keysSent(By locator, CharSequence... keys) {
		sentKeys.computeIfAbsent(locator, _ -> new ArrayList<>()).add(String.join("", keys));
	}

	@Override
	public Navigation navigate() {
		return new Navigation() {
			@Override
			public void to(String url) {
				if (navigateFailure != null) {
					throw navigateFailure;
				}
				navigatedUrls.add(url);
				if (navigating && !neverLoading.contains(url)) {
					currentUrl = redirects.getOrDefault(url, url);
				}
			}

			@Override
			public void to(URL url) {
				throw new UnsupportedOperationException();
			}

			@Override
			public void back() {
				throw new UnsupportedOperationException();
			}

			@Override
			public void forward() {
				throw new UnsupportedOperationException();
			}

			@Override
			public void refresh() {
				throw new UnsupportedOperationException();
			}
		};
	}

	@Override
	public void close() {
		throw new UnsupportedOperationException();
	}

	@Override
	public void get(String url) {
		throw new UnsupportedOperationException();
	}

	@Override
	public String getTitle() {
		throw new UnsupportedOperationException();
	}

	@Override
	public List<WebElement> findElements(By by) {
		return absentLocators.contains(by) ? List.of() : List.of(new StubWebElement(by, this));
	}

	@Override
	public String getPageSource() {
		throw new UnsupportedOperationException();
	}

	@Override
	public Set<String> getWindowHandles() {
		throw new UnsupportedOperationException();
	}

	@Override
	public String getWindowHandle() {
		throw new UnsupportedOperationException();
	}

	@Override
	public TargetLocator switchTo() {
		throw new UnsupportedOperationException();
	}

	@Override
	public Options manage() {
		throw new UnsupportedOperationException();
	}

	private static final class StubWebElement implements WebElement {
		private final By locator;
		private final RecordingWebDriver driver;

		private StubWebElement(By locator, RecordingWebDriver driver) {
			this.locator = locator;
			this.driver = driver;
		}

		@Override
		public void click() {
			driver.clicked(locator);
		}

		@Override
		public String getText() {
			return driver.textOfTheBody(locator);
		}

		@Override
		public void submit() {
			throw new UnsupportedOperationException();
		}

		@Override
		public void sendKeys(CharSequence... keysToSend) {
			driver.keysSent(locator, keysToSend);
		}

		@Override
		public void clear() {
			throw new UnsupportedOperationException();
		}

		@Override
		public String getTagName() {
			throw new UnsupportedOperationException();
		}

		@Override
		public String getAttribute(String name) {
			throw new UnsupportedOperationException();
		}

		@Override
		public boolean isSelected() {
			throw new UnsupportedOperationException();
		}

		@Override
		public boolean isEnabled() {
			throw new UnsupportedOperationException();
		}

		@Override
		public List<WebElement> findElements(By by) {
			throw new UnsupportedOperationException();
		}

		@Override
		public WebElement findElement(By by) {
			throw new UnsupportedOperationException();
		}

		@Override
		public boolean isDisplayed() {
			throw new UnsupportedOperationException();
		}

		@Override
		public Point getLocation() {
			throw new UnsupportedOperationException();
		}

		@Override
		public Dimension getSize() {
			throw new UnsupportedOperationException();
		}

		@Override
		public Rectangle getRect() {
			throw new UnsupportedOperationException();
		}

		@Override
		public String getCssValue(String propertyName) {
			throw new UnsupportedOperationException();
		}

		@Override
		public <X> X getScreenshotAs(OutputType<X> target) {
			throw new UnsupportedOperationException();
		}
	}
}
