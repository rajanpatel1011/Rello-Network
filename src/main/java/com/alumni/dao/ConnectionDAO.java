package com.alumni.dao;

import java.sql.Connection;
import java.sql.CallableStatement;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ConnectionDAO {
	private static final Logger logger = LoggerFactory.getLogger(ConnectionDAO.class);
	private static final Pattern SQL_STRING_LITERAL = Pattern.compile("'(?:''|[^'])*'");
	private static final String DB_CLASS = "com.mysql.cj.jdbc.Driver";
	private static final String DEFAULT_DB_URL = "jdbc:mysql://localhost:3306/aumninw";
	private static final String DEFAULT_DB_USERNAME = "root";
	private static final String DEFAULT_DB_PASSWORD = "";
	private static final String PROPERTIES_FILE = "config/database.properties";
	private static volatile DataSource springDataSource;

	private ConnectionDAO() {
	}

	/**
	 * Registers the Spring-managed {@link DataSource} so legacy JDBC DAOs share
	 * the configured H2 or MySQL/MariaDB connection pool.
	 */
	public static void setDataSource(DataSource dataSource) {
		springDataSource = dataSource;
	}

	public static Connection getConnection() throws SQLException {
		DataSource dataSource = springDataSource;
		if (dataSource != null) {
			try {
				return trace(dataSource.getConnection());
			} catch (SQLException exception) {
				logger.error("Could not acquire a database connection", exception);
				throw exception;
			}
		}
		try {
			Class.forName(DB_CLASS);
			Properties properties = loadProperties();
			String url = firstConfiguredValue("DB_URL", "JDBC_DATABASE_URL");
			String username = firstConfiguredValue("DB_USERNAME", "JDBC_DATABASE_USERNAME");
			String password = firstConfiguredValue("DB_PASSWORD", "JDBC_DATABASE_PASSWORD");

			if (url == null) {
				url = properties.getProperty("db.url", DEFAULT_DB_URL);
			}
			if (username == null) {
				username = properties.getProperty("db.username", DEFAULT_DB_USERNAME);
			}
			if (password == null) {
				password = properties.getProperty("db.password", DEFAULT_DB_PASSWORD);
			}

			Connection connection = DriverManager.getConnection(url, username, password);
			return trace(connection);
		} catch (ClassNotFoundException e) {
			throw new SQLException("MySQL JDBC driver is not available", e);
		} catch (SQLException exception) {
			logger.error("Could not acquire a database connection", exception);
			throw exception;
		}
	}

	private static Connection trace(Connection connection) {
		return (Connection) Proxy.newProxyInstance(
				ConnectionDAO.class.getClassLoader(),
				new Class<?>[]{Connection.class},
				(proxy, method, arguments) -> invokeAndTrace(connection, method, arguments, null));
	}

	private static Object invokeAndTrace(Object target, Method method, Object[] arguments, String sql)
			throws Throwable {
		String statementSql = sql;
		if ((target instanceof Statement && method.getName().startsWith("execute")
				|| target instanceof Connection && method.getName().startsWith("prepare"))
				&& arguments != null
				&& arguments.length > 0 && arguments[0] instanceof String suppliedSql) {
			statementSql = suppliedSql;
		}

		try {
			Object result = method.invoke(target, arguments);
			if (result instanceof Statement statement) {
				String preparedSql = method.getName().startsWith("prepare")
						&& arguments != null && arguments.length > 0 && arguments[0] instanceof String value
						? value : statementSql;
				return trace(statement, preparedSql);
			}
			if (result instanceof ResultSet resultSet) {
				return trace(resultSet, statementSql);
			}
			return result;
		} catch (InvocationTargetException exception) {
			Throwable cause = exception.getCause();
			if (cause instanceof SQLException sqlException) {
				logDatabaseFailure(method.getName(), statementSql, sqlException);
			}
			throw cause;
		}
	}

	private static Statement trace(Statement statement, String sql) {
		Class<?> statementType = statement instanceof CallableStatement ? CallableStatement.class
				: statement instanceof PreparedStatement ? PreparedStatement.class : Statement.class;
		return (Statement) Proxy.newProxyInstance(
				ConnectionDAO.class.getClassLoader(),
				new Class<?>[]{statementType},
				(proxy, method, arguments) -> invokeAndTrace(statement, method, arguments, sql));
	}

	private static ResultSet trace(ResultSet resultSet, String sql) {
		return (ResultSet) Proxy.newProxyInstance(
				ConnectionDAO.class.getClassLoader(),
				new Class<?>[]{ResultSet.class},
				(proxy, method, arguments) -> invokeAndTrace(resultSet, method, arguments, sql));
	}

	private static void logDatabaseFailure(String operation, String sql, SQLException exception) {
		String location = StackWalker.getInstance().walk(frames -> frames
				.filter(frame -> frame.getClassName().startsWith("com.alumni.")
						&& !frame.getClassName().equals(ConnectionDAO.class.getName()))
				.findFirst()
				.map(frame -> frame.getClassName() + "#" + frame.getMethodName()
						+ ":" + frame.getLineNumber())
				.orElse("unknown caller"));
		String safeSql = sql == null ? "<connection operation>"
				: SQL_STRING_LITERAL.matcher(sql).replaceAll("'[redacted]'");
		logger.error("Database operation {} failed in {}. SQL: {}", operation, location, safeSql, exception);
	}

	private static Properties loadProperties() {
		Properties properties = new Properties();
		Path propertiesPath = Paths.get(PROPERTIES_FILE);

		if (Files.isRegularFile(propertiesPath)) {
			try (InputStream input = Files.newInputStream(propertiesPath)) {
				properties.load(input);
			} catch (IOException e) {
				throw new IllegalStateException("Could not read " + PROPERTIES_FILE, e);
			}
		} else {
			try (InputStream input = ConnectionDAO.class.getClassLoader().getResourceAsStream("database.properties")) {
				if (input != null) {
					properties.load(input);
				}
			} catch (IOException e) {
				throw new IllegalStateException("Could not read database.properties", e);
			}
		}
		return properties;
	}

	private static String firstConfiguredValue(String... names) {
		for (String name : names) {
			String value = System.getenv(name);
			if (value != null && !value.trim().isEmpty()) {
				return value.trim();
			}
		}
		return null;
	}

	public static void closeConnection(Connection connection) {
		try {
			if (connection != null && !connection.isClosed()) {
				connection.close();
			}
		} catch (SQLException e) {
			logger.error("Could not close database connection", e);
		}
	}
}
