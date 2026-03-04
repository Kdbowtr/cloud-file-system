package com.cloudfile.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    @Autowired
    private JavaMailSender mailSender;

    @Value("${spring.mail.username}")
    private String fromEmail;

    public void sendPasswordResetEmail(String toEmail, String resetLink) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromEmail);
        message.setTo(toEmail);
        message.setSubject("密码重置 - 云文件管理系统");
        message.setText(
                "您好，\n\n" +
                        "您请求重置密码。请点击以下链接重置您的密码：\n\n" +
                        resetLink + "\n\n" +
                        "该链接将在1小时内有效。\n\n" +
                        "如果您没有请求重置密码，请忽略此邮件。\n\n" +
                        "云文件管理系统"
        );
        System.out.println("邮件发送```````");
        mailSender.send(message);
        System.out.println("邮件发送完成");
    }
}
