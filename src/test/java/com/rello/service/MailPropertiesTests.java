package com.rello.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

class MailPropertiesTests {
	@TempDir
	Path tempDir;

	@Test
	void applicationPropertiesImportsOptionalMailPropertiesFile() throws IOException {
		Properties properties = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));

		assertEquals("optional:file:./config/admin-bootstrap.properties,optional:file:./config/dev-users-bootstrap.properties,optional:file:./config/mail.properties",
				properties.getProperty("spring.config.import"));
		assertEquals("${SPRING_MAIL_HOST:localhost}", properties.getProperty("spring.mail.host"));
		assertEquals("${SPRING_MAIL_PORT:1025}", properties.getProperty("spring.mail.port"));
		assertEquals("${EMAIL_FROM:${spring.mail.username:}}", properties.getProperty("rello.email.from"));
		assertEquals("${SPRING_MAIL_SMTP_AUTH:false}",
				properties.getProperty("spring.mail.properties.mail.smtp.auth"));
		assertEquals("${SPRING_MAIL_SMTP_STARTTLS_ENABLE:false}",
				properties.getProperty("spring.mail.properties.mail.smtp.starttls.enable"));
		assertEquals("${SPRING_MAIL_SMTP_SSL_ENABLE:false}",
				properties.getProperty("spring.mail.properties.mail.smtp.ssl.enable"));
		assertEquals("${SPRING_MAIL_CONNECTION_TIMEOUT:5000}",
				properties.getProperty("spring.mail.properties.mail.smtp.connectiontimeout"));
		assertEquals("${SPRING_MAIL_TIMEOUT:5000}",
				properties.getProperty("spring.mail.properties.mail.smtp.timeout"));
		assertEquals("${SPRING_MAIL_WRITE_TIMEOUT:5000}",
				properties.getProperty("spring.mail.properties.mail.smtp.writetimeout"));
	}

	@Test
	void importsMailPropertiesFileAndFallsBackFromAddressToUsername() throws IOException {
		Path mailProps = tempDir.resolve("mail.properties");
		Files.writeString(mailProps, """
				spring.mail.host=smtp.provider.test
				spring.mail.port=587
				spring.mail.username=sender@provider.test
				spring.mail.properties.mail.smtp.auth=true
				spring.mail.properties.mail.smtp.starttls.enable=true
				spring.mail.properties.mail.smtp.ssl.enable=false
				spring.mail.properties.mail.smtp.connectiontimeout=7000
				spring.mail.properties.mail.smtp.timeout=8000
				spring.mail.properties.mail.smtp.writetimeout=9000
				""");

		StandardEnvironment environment = loadEnvironmentWithAdditionalFile(mailProps);

		assertEquals("smtp.provider.test", environment.getProperty("spring.mail.host"));
		assertEquals("587", environment.getProperty("spring.mail.port"));
		assertEquals("sender@provider.test", environment.getProperty("spring.mail.username"));
		assertEquals("sender@provider.test", environment.getProperty("rello.email.from"));
		assertEquals("true", environment.getProperty("spring.mail.properties.mail.smtp.auth"));
		assertEquals("true", environment.getProperty("spring.mail.properties.mail.smtp.starttls.enable"));
		assertEquals("false", environment.getProperty("spring.mail.properties.mail.smtp.ssl.enable"));
		assertEquals("7000", environment.getProperty("spring.mail.properties.mail.smtp.connectiontimeout"));
		assertEquals("8000", environment.getProperty("spring.mail.properties.mail.smtp.timeout"));
		assertEquals("9000", environment.getProperty("spring.mail.properties.mail.smtp.writetimeout"));
	}

	@Test
	void explicitFromAddressInMailPropertiesOverridesUsernameFallback() throws IOException {
		Path mailProps = tempDir.resolve("mail.properties");
		Files.writeString(mailProps, """
				spring.mail.username=login@provider.test
				rello.email.from=noreply@domain.test
				""");

		StandardEnvironment environment = loadEnvironmentWithAdditionalFile(mailProps);

		assertEquals("login@provider.test", environment.getProperty("spring.mail.username"));
		assertEquals("noreply@domain.test", environment.getProperty("rello.email.from"));
	}

	private StandardEnvironment loadEnvironmentWithAdditionalFile(Path mailProps) {
		StandardEnvironment environment = new StandardEnvironment();
		String fileLocation = "optional:file:" + mailProps.toAbsolutePath().toString().replace('\\', '/');
		environment.getPropertySources().addFirst(new MapPropertySource(
				"testConfigLocation",
				Map.of(
						"spring.config.location", "classpath:application.properties",
						"spring.config.additional-location", fileLocation)));
		ConfigDataEnvironmentPostProcessor.applyTo(environment);
		return environment;
	}
}
