package com.rello.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class EmailDeliveryServiceTests {
	@Test
	void sendsVerificationMessageUsingConfiguredSenderAddress() {
		JavaMailSender mailSender = mock(JavaMailSender.class);
		EmailDeliveryService service = new EmailDeliveryService(mailSender, "rello@example.com");

		service.sendVerificationCode("student@example.com", "A1B2C3");

		var message = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender).send(message.capture());
		assertEquals("rello@example.com", message.getValue().getFrom());
		assertEquals("student@example.com", message.getValue().getTo()[0]);
		assertEquals("Rello Network", message.getValue().getSubject());
		assertEquals("Your Rello Network email verification code is: A1B2C3", message.getValue().getText());
	}

	@Test
	void rejectsMissingSenderAddressWithoutSending() {
		JavaMailSender mailSender = mock(JavaMailSender.class);
		EmailDeliveryService service = new EmailDeliveryService(mailSender, " ");

		assertThrows(MailSendException.class, () -> service.sendVerificationCode("student@example.com", "A1B2C3"));
		verify(mailSender, org.mockito.Mockito.never()).send(any(SimpleMailMessage.class));
	}

	@Test
	void sendsSupportReplyUsingConfiguredSenderAddress() {
		JavaMailSender mailSender = mock(JavaMailSender.class);
		EmailDeliveryService service = new EmailDeliveryService(mailSender, "rello@example.com");

		service.sendSupportReply("member@example.com", "Thanks for contacting us.");

		var message = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender).send(message.capture());
		assertEquals("rello@example.com", message.getValue().getFrom());
		assertEquals("member@example.com", message.getValue().getTo()[0]);
		assertEquals("Rello Network Support Reply", message.getValue().getSubject());
		assertEquals("Thanks for contacting us.", message.getValue().getText());
	}
}
