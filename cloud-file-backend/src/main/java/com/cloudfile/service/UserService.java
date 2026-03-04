package com.cloudfile.service;

import com.cloudfile.entity.User;
import com.cloudfile.entity.PasswordResetToken;
import com.cloudfile.repository.UserRepository;
import com.cloudfile.repository.PasswordResetTokenRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
public class UserService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetTokenRepository tokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EmailService emailService;

    // 获取用户信息
    public User getUserInfo(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("用户不存在"));
    }

    // 更新用户名
    public User updateUsername(String currentUsername, String newUsername) {
        User user = getUserInfo(currentUsername);

        if (userRepository.existsByUsername(newUsername)) {
            throw new RuntimeException("用户名已被使用");
        }

        user.setUsername(newUsername);
        return userRepository.save(user);
    }

    // 更新邮箱
    public User updateEmail(String username, String newEmail) {
        User user = getUserInfo(username);

        if (userRepository.existsByEmail(newEmail)) {
            throw new RuntimeException("邮箱已被使用");
        }

        user.setEmail(newEmail);
        return userRepository.save(user);
    }

    // 修改密码
    public void changePassword(String username, String oldPassword, String newPassword) {
        User user = getUserInfo(username);

        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new RuntimeException("原密码错误");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    // 发起密码重置
    @Transactional
    public void initiatePasswordReset(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("该邮箱未注册"));

        // 删除旧的重置令牌
        tokenRepository.deleteByUserId(user.getId());

        // 生成新令牌
        String token = UUID.randomUUID().toString();
        PasswordResetToken resetToken = new PasswordResetToken(token, user);
        tokenRepository.save(resetToken);

        // 发送邮件
        String resetLink = "https://video.u355819.nyat.app:52714/reset-password?token=" + token;//localhost:8081
        emailService.sendPasswordResetEmail(user.getEmail(), resetLink);
    }

    // 重置密码
    @Transactional
    public void resetPassword(String token, String newPassword) {
        PasswordResetToken resetToken = tokenRepository.findByToken(token)
                .orElseThrow(() -> new RuntimeException("无效的重置链接"));

        if (resetToken.getUsed()) {
            throw new RuntimeException("该重置链接已使用");
        }

        if (resetToken.isExpired()) {
            throw new RuntimeException("重置链接已过期");
        }

        // 更新密码
        User user = resetToken.getUser();
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        // 标记令牌已使用
        resetToken.setUsed(true);
        tokenRepository.save(resetToken);
    }
}