package com.cloudfile.service;

import com.cloudfile.entity.User;
import com.cloudfile.entity.Role;
import com.cloudfile.repository.UserRepository;
import com.cloudfile.repository.RoleRepository;
import com.cloudfile.dto.request.LoginRequest;
import com.cloudfile.dto.request.RegisterRequest;
import com.cloudfile.util.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Service
public class AuthService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private JwtUtil jwtUtil;

    public String login(LoginRequest loginRequest) {
        System.out.println("========== 登录请求开始 ==========");
        System.out.println("用户名: " + loginRequest.getUsername());

        try {
            // 查询用户
            User user = userRepository.findByUsername(loginRequest.getUsername())
                    .orElseThrow(() -> {
                        System.out.println("❌ 用户不存在: " + loginRequest.getUsername());
                        return new RuntimeException("用户名或密码错误");
                    });

            System.out.println("✅ 找到用户: " + user.getUsername());
            System.out.println("数据库中的密码: " + user.getPassword());

            // 验证密码
            boolean passwordMatch = passwordEncoder.matches(
                    loginRequest.getPassword(),
                    user.getPassword()
            );

            System.out.println("输入的密码: " + loginRequest.getPassword());
            System.out.println("密码匹配结果: " + passwordMatch);

            if (!passwordMatch) {
                System.out.println("❌ 密码不匹配！");
                throw new RuntimeException("用户名或密码错误");
            }

            // 使用 AuthenticationManager 进行认证
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            loginRequest.getUsername(),
                            loginRequest.getPassword()
                    )
            );

            SecurityContextHolder.getContext().setAuthentication(authentication);

            // 生成 JWT Token
            String token = jwtUtil.generateToken(loginRequest.getUsername());

            System.out.println("✅ 登录成功，生成 Token: " + token.substring(0, 20) + "...");
            System.out.println("========== 登录请求结束 ==========");
            return token;

        } catch (AuthenticationException e) {
            System.out.println("❌ 认证失败: " + e.getMessage());
            System.out.println("========== 登录请求结束 ==========");
            throw new RuntimeException("用户名或密码错误");
        } catch (Exception e) {
            System.out.println("❌ 登录异常: " + e.getMessage());
            e.printStackTrace();
            System.out.println("========== 登录请求结束 ==========");
            throw new RuntimeException("登录失败: " + e.getMessage());
        }
    }

    public User register(RegisterRequest registerRequest) {
        System.out.println("========== 注册请求开始 ==========");
        System.out.println("用户名: " + registerRequest.getUsername());
        System.out.println("邮箱: " + registerRequest.getEmail());

        // 检查用户名是否存在
        if (userRepository.existsByUsername(registerRequest.getUsername())) {
            System.out.println("❌ 用户名已存在");
            throw new RuntimeException("用户名已存在");
        }

        // 检查邮箱是否存在
        if (userRepository.existsByEmail(registerRequest.getEmail())) {
            System.out.println("❌ 邮箱已被注册");
            throw new RuntimeException("邮箱已被注册");
        }

        // 创建新用户
        User user = new User();
        user.setUsername(registerRequest.getUsername());
        user.setEmail(registerRequest.getEmail());

        // 加密密码
        String encodedPassword = passwordEncoder.encode(registerRequest.getPassword());
        user.setPassword(encodedPassword);

        System.out.println("原始密码: " + registerRequest.getPassword());
        System.out.println("加密后密码: " + encodedPassword);

        // 分配默认角色
        Role userRole = roleRepository.findByName("ROLE_USER")
                .orElseThrow(() -> {
                    System.out.println("❌ 角色不存在");
                    return new RuntimeException("系统错误：角色不存在");
                });

        Set<Role> roles = new HashSet<>();
        roles.add(userRole);
        user.setRoles(roles);
        user.setCreatedAt(LocalDateTime.now());
        // 保存用户
        User savedUser = userRepository.save(user);

        System.out.println("✅ 注册成功，用户ID: " + savedUser.getId());
        System.out.println("========== 注册请求结束 ==========");

        return savedUser;
    }
}