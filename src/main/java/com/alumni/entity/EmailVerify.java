package com.alumni.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * JPA entity mapped to the {@code emailverify} table introduced in
 * {@code 001-phase1-email-verification.sql}.
 */
@Entity
@Table(name = "emailverify")
public class EmailVerify {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "very_id")
	private Integer id;

	@Column(name = "token", nullable = false, length = 16)
	private String token;

	@Column(name = "code", nullable = false, length = 16)
	private String code;

	public EmailVerify() {
	}

	public EmailVerify(String token, String code) {
		this.token = token;
		this.code = code;
	}

	public Integer getId() {
		return id;
	}

	public void setId(Integer id) {
		this.id = id;
	}

	public String getToken() {
		return token;
	}

	public void setToken(String token) {
		this.token = token;
	}

	public String getCode() {
		return code;
	}

	public void setCode(String code) {
		this.code = code;
	}
}
