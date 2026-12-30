package com.nep.yozora.user.mail;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.config.properties.AuthProperties;
import com.nep.yozora.user.model.enums.EmailCodePurpose;
import com.nep.yozora.user.utils.EmailUtils;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;

/**
 * 基于 Spring Boot JavaMailSender 的标准 SMTP 验证码邮件发送器
 */
@Slf4j
@Component
public class EmailMailSender {
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final AuthProperties authProperties;
    private final String defaultMailUsername;

    public EmailMailSender(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            AuthProperties authProperties,
            @Value("${spring.mail.username:}") String defaultMailUsername) {
        this.mailSenderProvider = mailSenderProvider;
        this.authProperties = authProperties;
        this.defaultMailUsername = defaultMailUsername;
    }

    /**
     * 发送一次性邮箱验证码邮件
     *
     * @param recipient 收件人邮箱（已小写归一化）
     * @param purpose   验证码用途
     * @param code      明文验证码
     * @param ttl       有效期
     */
    public void sendVerificationCode(String recipient, EmailCodePurpose purpose, String code, Duration ttl) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        String fromAddress = resolveFromAddress();
        if (mailSender == null || !StringUtils.hasText(fromAddress)) {
            log.error("SMTP 邮件发送器未就绪: hasMailSender={}, hasFromAddress={}",
                    mailSender != null, StringUtils.hasText(fromAddress));
            throw new BusinessException(UserApiCode.EMAIL_SEND_FAILED);
        }

        long expireMinutes = Math.max(1L, ttl.toMinutes());
        String subject = "[Yozora] " + purpose.displayName() + "验证码";
        String htmlBody = buildHtmlBody(purpose, code, expireMinutes);

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            String fromName = authProperties.emailCode().mailFromName();
            if (StringUtils.hasText(fromName)) {
                helper.setFrom(fromAddress, fromName.strip());
            } else {
                helper.setFrom(fromAddress);
            }
            helper.setTo(recipient);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            mailSender.send(message);
        } catch (MailException | MessagingException | UnsupportedEncodingException ex) {
            log.error("验证码邮件发送失败: recipient={}, purpose={}", EmailUtils.mask(recipient), purpose, ex);
            throw new BusinessException(UserApiCode.EMAIL_SEND_FAILED);
        }
    }

    private String resolveFromAddress() {
        String configuredFrom = authProperties.emailCode().mailFrom();
        if (StringUtils.hasText(configuredFrom)) {
            return configuredFrom.strip();
        }
        return StringUtils.hasText(defaultMailUsername) ? defaultMailUsername.strip() : null;
    }

    private String buildHtmlBody(EmailCodePurpose purpose, String code, long expireMinutes) {
        return """
                <div style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif; max-width: 520px; margin: 0 auto; padding: 28px 24px; color: #1f2937; background: #ffffff; border: 1px solid #e5e7eb; border-radius: 12px;">
                  <div style="font-size: 20px; font-weight: 700; color: #111827; margin-bottom: 16px;">Yozora 邮箱验证</div>
                  <p style="font-size: 14px; line-height: 1.7; margin: 0 0 16px;">
                    你正在进行 <strong>%s</strong> 操作，本次一次性验证码为：
                  </p>
                  <div style="font-size: 30px; font-weight: 700; letter-spacing: 8px; text-align: center; padding: 16px 20px; margin: 16px 0 20px; background: #f3f4f6; color: #111827; border-radius: 8px;">
                    %s
                  </div>
                  <p style="font-size: 13px; line-height: 1.6; color: #4b5563; margin: 0 0 8px;">
                    验证码将在 <strong>%d 分钟</strong> 内有效，请勿向他人泄露。
                  </p>
                  <p style="font-size: 12px; line-height: 1.6; color: #9ca3af; margin: 0;">
                    如非本人操作，请忽略此邮件。
                  </p>
                </div>
                """.formatted(purpose.displayName(), code, expireMinutes);
    }
}
