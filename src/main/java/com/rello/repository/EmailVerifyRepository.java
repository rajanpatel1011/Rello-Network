package com.rello.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.rello.entity.EmailVerify;

public interface EmailVerifyRepository extends JpaRepository<EmailVerify, Integer> {
	Optional<EmailVerify> findByTokenAndCode(String token, String code);
}
