package dev.schoenberg.evergore.protocolParser.database;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.j256.ormlite.jdbc.JdbcDatabaseConnection;
import com.j256.ormlite.jdbc.JdbcPooledConnectionSource;
import com.j256.ormlite.logger.Logger;
import com.j256.ormlite.support.DatabaseConnection;

final class ObservedConnectionSource extends JdbcPooledConnectionSource {
	private record Injection(String sql, Throwable failure) {}

	private final Set<Statement> openStatements = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));
	private final AtomicInteger closedConnections = new AtomicInteger();
	private final AtomicInteger injectionsFired = new AtomicInteger();
	private final AtomicReference<Injection> nextInjection = new AtomicReference<>();

	ObservedConnectionSource(String url) throws SQLException {
		super(url);
	}

	int openStatements() {
		return openStatements.size();
	}

	int closedConnections() {
		return closedConnections.get();
	}

	int injectionsFired() {
		return injectionsFired.get();
	}

	void failTheNext(String sql, Throwable failure) {
		nextInjection.set(new Injection(sql, failure));
	}

	@Override
	protected DatabaseConnection makeConnection(Logger logger) throws SQLException {
		Connection real = ((JdbcDatabaseConnection) super.makeConnection(logger)).getUnderlyingConnection();
		return new JdbcDatabaseConnection(observed(real));
	}

	@Override
	public void close() throws SQLException {
		try {
			super.close();
		} catch (SQLException | RuntimeException failure) {
			throw failure;
		} catch (Exception failure) {
			throw new SQLException(failure);
		}
	}

	private Connection observed(Connection real) {
		return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class}, (proxy, method, args) -> {
			if (method.getName().equals("close")) {
				closedConnections.incrementAndGet();
			}
			Object result = invoke(real, method, args);
			if (result instanceof Statement statement) {
				return observed(statement, method.getReturnType(), textOf(args));
			}
			return result;
		});
	}

	private Object observed(Statement statement, Class<?> type, String preparedSql) {
		Class<?> kind = PreparedStatement.class.isAssignableFrom(type) ? type : Statement.class;
		openStatements.add(statement);
		InvocationHandler handler = (proxy, method, args) -> {
			if (method.getName().equals("close")) {
				openStatements.remove(statement);
			}
			if (method.getName().startsWith("execute")) {
				failIfInjected(args == null || args.length == 0 ? preparedSql : textOf(args));
			}
			return invoke(statement, method, args);
		};
		return Proxy.newProxyInstance(Statement.class.getClassLoader(), new Class<?>[]{kind}, handler);
	}

	private void failIfInjected(String sql) throws Throwable {
		Injection pending = nextInjection.get();
		if (pending != null && pending.sql().equals(sql) && nextInjection.compareAndSet(pending, null)) {
			injectionsFired.incrementAndGet();
			throw pending.failure();
		}
	}

	private static String textOf(Object[] args) {
		return args != null && args.length > 0 && args[0] instanceof String text ? text : "";
	}

	private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
		try {
			return method.invoke(target, args);
		} catch (InvocationTargetException failure) {
			throw failure.getCause();
		}
	}
}
