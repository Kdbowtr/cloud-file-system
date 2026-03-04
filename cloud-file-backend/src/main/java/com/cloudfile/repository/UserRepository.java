package com.cloudfile.repository;

import com.cloudfile.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    // 根据用户名查询
    Optional<User> findByUsername(String username);

    // 根据邮箱查询
    Optional<User> findByEmail(String email);

    // 检查用户名是否存在
    Boolean existsByUsername(String username);

    // 检查邮箱是否存在
    Boolean existsByEmail(String email);

    /**
     * 查询所有过期的VIP用户
     */
    List<User> findByIsVipTrueAndVipExpireAtBefore(LocalDateTime dateTime);
}