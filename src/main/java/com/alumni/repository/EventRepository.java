package com.alumni.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.alumni.entity.Event;

public interface EventRepository extends JpaRepository<Event, Integer> {
	List<Event> findByFlagOrderByDateTimeDescIdDesc(Integer flag);
}
