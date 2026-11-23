package com.example.timesheet.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Password hashing (PRD section 4: "Gunakan library autentikasi framework untuk
 * hashing password").
 *
 * <p>{@link BCryptPasswordEncoder} is Spring Security's own implementation, so
 * the seed hashes in {@code V2__seed.sql} and the hashes written when admins
 * create accounts (P3) all share one algorithm and format. The plaintext
 * password is never stored or logged.
 */
@Configuration
public class PasswordEncoderConfig {

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

}
