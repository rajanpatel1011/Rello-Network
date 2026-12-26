package com.alumni.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * JPA entity mapped to the {@code tempuserdata} table including the verification
 * columns added in {@code 001-phase1-email-verification.sql}.
 */
@Entity
@Table(name = "tempuserdata")
public class TempUserData {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "tempUID")
	private Integer id;

	@Column(name = "enr_no", nullable = false, length = 45)
	private String enrollmentNo = "";

	@Column(name = "f_name", nullable = false, length = 45)
	private String firstName = "";

	@Column(name = "l_name", nullable = false, length = 45)
	private String lastName = "";

	@Column(name = "gender", nullable = false, length = 1)
	private String gender = "";

	@Column(name = "dob")
	private LocalDateTime dob;

	@Column(name = "email_Id", nullable = false, length = 45)
	private String emailId = "";

	@Column(name = "p_id", nullable = false)
	private Integer passoutYearId = 0;

	@Column(name = "b_id", nullable = false)
	private Integer branchId = 0;

	@Column(name = "email_verify", nullable = false)
	private Integer emailVerify = 0;

	@Column(name = "very_codeId")
	private Integer veryCodeId;

	@Column(name = "verify_flag", nullable = false)
	private Integer verifyFlag = 0;

	@Column(name = "application_status", nullable = false, length = 32)
	private String applicationStatus = "PENDING_EMAIL";

	public Integer getId() {
		return id;
	}

	public void setId(Integer id) {
		this.id = id;
	}

	public String getEnrollmentNo() {
		return enrollmentNo;
	}

	public void setEnrollmentNo(String enrollmentNo) {
		this.enrollmentNo = enrollmentNo;
	}

	public String getFirstName() {
		return firstName;
	}

	public void setFirstName(String firstName) {
		this.firstName = firstName;
	}

	public String getLastName() {
		return lastName;
	}

	public void setLastName(String lastName) {
		this.lastName = lastName;
	}

	public String getGender() {
		return gender;
	}

	public void setGender(String gender) {
		this.gender = gender;
	}

	public LocalDateTime getDob() {
		return dob;
	}

	public void setDob(LocalDateTime dob) {
		this.dob = dob;
	}

	public String getEmailId() {
		return emailId;
	}

	public void setEmailId(String emailId) {
		this.emailId = emailId;
	}

	public Integer getPassoutYearId() {
		return passoutYearId;
	}

	public void setPassoutYearId(Integer passoutYearId) {
		this.passoutYearId = passoutYearId;
	}

	public Integer getBranchId() {
		return branchId;
	}

	public void setBranchId(Integer branchId) {
		this.branchId = branchId;
	}

	public Integer getEmailVerify() {
		return emailVerify;
	}

	public void setEmailVerify(Integer emailVerify) {
		this.emailVerify = emailVerify;
	}

	public Integer getVeryCodeId() {
		return veryCodeId;
	}

	public void setVeryCodeId(Integer veryCodeId) {
		this.veryCodeId = veryCodeId;
	}

	public Integer getVerifyFlag() {
		return verifyFlag;
	}

	public void setVerifyFlag(Integer verifyFlag) {
		this.verifyFlag = verifyFlag;
	}

	public String getApplicationStatus() {
		return applicationStatus;
	}

	public void setApplicationStatus(String applicationStatus) {
		this.applicationStatus = applicationStatus;
	}
}
