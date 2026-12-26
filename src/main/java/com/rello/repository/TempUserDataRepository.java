package com.rello.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.rello.entity.TempUserData;

public interface TempUserDataRepository extends JpaRepository<TempUserData, Integer> {
	Optional<TempUserData> findByEmailId(String emailId);
}
