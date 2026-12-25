package com.alumni.config;

import javax.sql.DataSource;

import org.springframework.stereotype.Component;

import com.alumni.dao.ConnectionDAO;

/**
 * Bridges Spring Boot's auto-configured {@link DataSource} to {@link ConnectionDAO}
 * so legacy JDBC DAOs work with both embedded H2 and dedicated MySQL/MariaDB databases.
 */
@Component
public class ConnectionDataSourceBridge {

	public ConnectionDataSourceBridge(DataSource dataSource) {
		ConnectionDAO.setDataSource(dataSource);
	}
}
