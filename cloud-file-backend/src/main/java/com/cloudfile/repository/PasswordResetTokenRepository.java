package com.cloudfile.repository;

import com.cloudfile.entity.PasswordResetToken;
import com.cloudfile.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;
import java.util.List;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    // 根据令牌查询
    Optional<PasswordResetToken> findByToken(String token);

    // 删除指定用户的所有令牌
    @Transactional
    @Modifying
    @Query("DELETE FROM PasswordResetToken t WHERE t.user.id = ?1")
    void deleteByUserId(Long userId);

    // ==================== 新增：根据用户查询所有令牌 ====================
    List<PasswordResetToken> findByUser(User user);

    // ==================== 新增：删除已过期的令牌 ====================
    @Transactional
    @Modifying
    @Query("DELETE FROM PasswordResetToken t WHERE t.expiryDate < CURRENT_TIMESTAMP")
    void deleteExpiredTokens();
}