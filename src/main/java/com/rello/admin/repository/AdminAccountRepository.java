package com.rello.admin.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.rello.admin.entity.AdminAccount;

public interface AdminAccountRepository extends JpaRepository<AdminAccount, Long> {
	Optional<AdminAccount> findByUsernameIgnoreCase(String username);
}
