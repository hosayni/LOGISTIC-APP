package com.smartlogistics.driver.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class OtpMailService {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${mail.from:no-reply@smartlogistics.local}")
    private String fromAddress;

    public boolean sendDeliveryOtp(String recipientEmail, Long assignmentId, Long shipmentId, String code) {
        if (mailSender == null) {
            log.info("JavaMailSender non configuré — OTP pour affectation #{} (envoi simulé vers {})",
                    assignmentId, recipientEmail);
            return false;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(recipientEmail);
            message.setSubject("SmartLogistics — Code OTP de livraison #" + shipmentId);
            message.setText("Votre code de confirmation de livraison pour le colis #" + shipmentId
                    + " (mission #" + assignmentId + ") est : " + code
                    + "\n\nCommuniquez ce code au chauffeur uniquement à la réception du colis.");
            mailSender.send(message);
            log.info("Email OTP envoyé via Mailpit/SMTP à {} pour affectation #{}", recipientEmail, assignmentId);
            return true;
        } catch (Exception ex) {
            log.warn("Envoi SMTP/Mailpit impossible ({}) — vérifiez que Mailpit tourne sur localhost:1025",
                    ex.getMessage());
            return false;
        }
    }
}
