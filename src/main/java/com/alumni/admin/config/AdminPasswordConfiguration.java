package com.alumni.admin.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class AdminPasswordConfiguration {
	@Bean
	PasswordEncoder adminPasswordEncoder() {
		return new BCryptPasswordEncoder();
	}
}
