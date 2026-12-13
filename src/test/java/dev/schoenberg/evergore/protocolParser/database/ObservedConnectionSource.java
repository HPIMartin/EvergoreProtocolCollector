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

import com.j256.ormlite.jdbc.JdbcDatabaseConnection;
import com.j256.ormlite.jdbc.JdbcPooledConnectionSource;
import com.j256.ormlite.logger.Logger;
import com.j256.ormlite.support.DatabaseConnection;

final class ObservedConnectionSource extends JdbcPooledConnectionSource {
	private final Set<Statement> openStatements = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

	ObservedConnectionSource(String url) throws SQLException {
		super(url);
	}

	int openStatements() {
		return openStatements.size();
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
			Object result = invoke(real, method, args);
			if (result instanceof Statement statement) {
				return observed(statement, method.getReturnType());
			}
			return result;
		});
	}

	private Object observed(Statement statement, Class<?> type) {
		Class<?> kind = PreparedStatement.class.isAssignableFrom(type) ? type : Statement.class;
		openStatements.add(statement);
		InvocationHandler handler = (proxy, method, args) -> {
			if (method.getName().equals("close")) {
				openStatements.remove(statement);
			}
			return invoke(statement, method, args);
		};
		return Proxy.newProxyInstance(Statement.class.getClassLoader(), new Class<?>[]{kind}, handler);
	}

	private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
		try {
			return method.invoke(target, args);
		} catch (InvocationTargetException failure) {
			throw failure.getCause();
		}
	}
}
