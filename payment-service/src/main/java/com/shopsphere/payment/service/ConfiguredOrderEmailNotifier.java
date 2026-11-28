package com.shopsphere.payment.service;
import org.slf4j.Logger;import org.slf4j.LoggerFactory;import org.springframework.beans.factory.ObjectProvider;import org.springframework.beans.factory.annotation.Value;import org.springframework.mail.SimpleMailMessage;import org.springframework.mail.javamail.JavaMailSender;import org.springframework.stereotype.Component;
@Component public class ConfiguredOrderEmailNotifier implements OrderEmailNotifier {
 private static final Logger log=LoggerFactory.getLogger(ConfiguredOrderEmailNotifier.class);private final ObjectProvider<JavaMailSender> provider;private final String mode,from;
 public ConfiguredOrderEmailNotifier(ObjectProvider<JavaMailSender> provider,@Value("${app.notifications.mode:console}") String mode,@Value("${app.mail.from:}") String from){this.provider=provider;this.mode=mode;this.from=from;}
 public void notify(String to,String subject,String body){if(to==null||to.isBlank())return;if(!"smtp".equalsIgnoreCase(mode)){log.info("LOCAL NOTIFICATION ONLY: {} for {}",subject,mask(to));return;}JavaMailSender mail=provider.getIfAvailable();if(mail==null)throw new IllegalStateException("SMTP is not configured");SimpleMailMessage m=new SimpleMailMessage();m.setFrom(from);m.setTo(to);m.setSubject(subject);m.setText(body);mail.send(m);}
 private String mask(String e){int at=e.indexOf('@');return at<1?"[redacted]":e.substring(0,1)+"***"+e.substring(at);}
}
