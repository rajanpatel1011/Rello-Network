package com.alumni.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * JPA entity mapped to the {@code event} table including the {@code flag}
 * visibility column added in {@code 002-phase3-event-visibility.sql}.
 */
@Entity
@Table(name = "event")
public class Event {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "evnt_Id")
	private Integer id;

	@Column(name = "title", length = 50)
	private String title;

	@Column(name = "evnt_Pic", length = 50)
	private String eventPic;

	@Column(name = "org_dat_time")
	private LocalDateTime orgDateTime;

	@Column(name = "description", length = 500)
	private String description;

	@Column(name = "date_time")
	private LocalDateTime dateTime;

	@Column(name = "flag", nullable = false)
	private Integer flag = 1;

	public Integer getId() {
		return id;
	}

	public void setId(Integer id) {
		this.id = id;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public String getEventPic() {
		return eventPic;
	}

	public void setEventPic(String eventPic) {
		this.eventPic = eventPic;
	}

	public LocalDateTime getOrgDateTime() {
		return orgDateTime;
	}

	public void setOrgDateTime(LocalDateTime orgDateTime) {
		this.orgDateTime = orgDateTime;
	}

	public String getDescription() {
		return description;
	}

	public void setDescription(String description) {
		this.description = description;
	}

	public LocalDateTime getDateTime() {
		return dateTime;
	}

	public void setDateTime(LocalDateTime dateTime) {
		this.dateTime = dateTime;
	}

	public Integer getFlag() {
		return flag;
	}

	public void setFlag(Integer flag) {
		this.flag = flag;
	}
}
