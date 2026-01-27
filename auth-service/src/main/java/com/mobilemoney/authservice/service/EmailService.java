package com.mobilemoney.authservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${app.email.from:exaubing@gmail.com}")
    private String fromEmail;

    @Value("${app.name:Mobile Money}")
    private String appName;

    public void sendPasswordResetOTP(String toEmail, String otp) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(toEmail);
            message.setSubject("🔐 Code de réinitialisation - " + appName);
            message.setText(createOTPEmailContent(otp));

            mailSender.send(message);
            log.info("✅ Email OTP envoyé à: {}", toEmail);

        } catch (MailException e) {
            log.error("❌ Erreur envoi email à: {}", toEmail, e);
            throw new RuntimeException("Erreur lors de l'envoi de l'email. Veuillez réessayer.");
        }
    }

    private String createOTPEmailContent(String otp) {
        return """
        Bonjour,
        
        Vous avez demandé une réinitialisation de votre identifiant de connexion.
        
        🔒 Votre code de vérification est : %s
        
        ⏱️ Ce code expirera dans 10 minutes.
        
        💡 Après vérification, vous pourrez définir :
           
           • Un nouveau PIN (4-6 chiffres) si vous êtes client/marchand/agent
         
        
        🛡️ Pour votre sécurité, ne partagez jamais ce code.
        
        Si vous n'êtes pas à l'origine de cette demande, 
        veuillez ignorer cet email.
        
        Cordialement,
        L'équipe %s
        """.formatted(otp, appName);
    }

    // Méthode de test
    public void testEmailConfiguration() {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(fromEmail);
            message.setSubject("🧪 Test configuration email - " + appName);
            message.setText("✅ Votre configuration SMTP fonctionne correctement!");

            mailSender.send(message);
            log.info("✅ Test email réussi! Configuration SMTP OK.");

        } catch (MailException e) {
            log.error("❌ Test email échoué: {}", e.getMessage());
            throw new RuntimeException("Configuration SMTP invalide: " + e.getMessage());
        }
    }
}