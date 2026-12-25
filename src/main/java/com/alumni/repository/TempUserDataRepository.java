package com.alumni.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.alumni.entity.TempUserData;

public interface TempUserDataRepository extends JpaRepository<TempUserData, Integer> {
	Optional<TempUserData> findByEmailId(String emailId);
}
