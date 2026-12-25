package dev.schoenberg.evergore.protocolParser.acceptance.world;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collection;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.LedgerName;

public class LedgerFaults {
	private final Set<String> unreadableMembers = ConcurrentHashMap.newKeySet();
	private final Set<LedgerName> unsavableLedgers = ConcurrentHashMap.newKeySet();
	private final ThreadLocal<Boolean> collecting = ThreadLocal.withInitial(() -> false);
	private volatile boolean figuresWithheld;
	private volatile boolean figuresRefused;
	private volatile boolean coursesWithheld;
	private volatile boolean collectionListRefused;

	public void makeUnreadable(String member) {
		unreadableMembers.add(member);
	}

	public void makeReadable(String member) {
		unreadableMembers.remove(member);
	}

	public void refuseToSave(LedgerName ledger) {
		unsavableLedgers.add(ledger);
	}

	public boolean refusesToSaveALedger() {
		return !unsavableLedgers.isEmpty();
	}

	public void refuseToSaveTheCollectionList() {
		collectionListRefused = true;
	}

	public <T> T guardCollectionHistory(Class<T> port, T history) {
		return guard(port, history, (method, arguments) -> collectionListRefused && (method.getName().equals("keep") || method.getName().equals("withdraw")));
	}

	public void withholdFigures() {
		figuresWithheld = true;
	}

	public void refuseToSaveFigures() {
		figuresRefused = true;
	}

	public void saveFiguresAgain() {
		figuresRefused = false;
	}

	public void withholdCourses() {
		coursesWithheld = true;
	}

	public <T> T guardStockReadings(Class<T> port, T readings) {
		return guard(port, readings, (method, arguments) -> coursesWithheld && method.getName().equals("courseOf"));
	}

	public boolean collecting() {
		return collecting.get();
	}

	public <T> T duringCollection(Supplier<T> collection) {
		collecting.set(true);
		try {
			return collection.get();
		} finally {
			collecting.remove();
		}
	}

	public <T> T guardLedger(LedgerName name, Class<T> port, T ledger) {
		return guard(port, ledger, (method, arguments) -> collecting.get() && (namesAnUnreadableMember(arguments) || writesToAnUnsavableLedger(name, method, arguments)));
	}

	public <T> T guardFigures(Class<T> port, T figures) {
		return guard(port, figures, (method, arguments) -> collecting.get() ? figuresRefused : figuresWithheld);
	}

	private boolean namesAnUnreadableMember(Object[] arguments) {
		return arguments != null && Arrays.stream(arguments).anyMatch(unreadableMembers::contains);
	}

	private boolean writesToAnUnsavableLedger(LedgerName name, Method method, Object[] arguments) {
		return unsavableLedgers.contains(name) && method.getName().equals("add") && arguments[0] instanceof Collection<?> rows && !rows.isEmpty();
	}

	private static <T> T guard(Class<T> port, T target, Fault fault) {
		return port.cast(Proxy.newProxyInstance(port.getClassLoader(), new Class<?>[]{port}, (proxy, method, arguments) -> {
			if (fault.strikes(method, arguments)) {
				throw new IllegalStateException("The acceptance scenario made this call fail: " + method.getName());
			}
			return invoke(target, method, arguments);
		}));
	}

	private static Object invoke(Object target, Method method, Object[] arguments) throws Throwable {
		try {
			return method.invoke(target, arguments);
		} catch (InvocationTargetException e) {
			throw e.getCause();
		}
	}

	private interface Fault {
		boolean strikes(Method method, Object[] arguments);
	}
}
