package com.cloudfile.config;

import com.cloudfile.security.JwtAuthenticationFilter;
import com.cloudfile.security.JwtAuthenticationEntryPoint;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {

    @Autowired
    private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;

    @Autowired
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Autowired
    private UserDetailsService userDetailsService;

    // 1. 配置 PasswordEncoder Bean
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // 2. 配置 AuthenticationManager Bean
    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }

    @Bean
    public Customizer<CsrfConfigurer<HttpSecurity>> csrfCustomizer() {
        return new Customizer<CsrfConfigurer<HttpSecurity>>() {
            @Override
            public void customize(CsrfConfigurer<HttpSecurity> httpSecurityCsrfConfigurer) {
                httpSecurityCsrfConfigurer.disable();
            }
        };
    }

    // 4. 配置 SecurityFilterChain
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // 禁用 CSRF（因为使用JWT,且支付回调需要）
                .csrf(csrfCustomizer())
                // 配置授权规则
                .authorizeHttpRequests(auth -> auth
                        // 认证相关接口
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers("/api/password-reset/**").permitAll()

                        // 文件共享和预览
                        .requestMatchers("/api/files/shared/**").permitAll()
                        .requestMatchers("/api/files/preview/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/shares/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/shares/*/folder").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/shares/*/batch").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/shares/*/batch/folder").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/shares/*/download/**").permitAll()
                        // ===== 支付相关接口 - 重要! =====
                        // 支付回调接口必须允许匿名访问(支付宝/微信会直接调用)
                        .requestMatchers("/api/payment/callback/**").permitAll()

                        // 调试接口 - 开发环境使用,生产环境建议删除或限制权限
                        .requestMatchers("/api/payment/debug/**").permitAll()

                        // 健康检查
                        .requestMatchers("/health", "/actuator/**").permitAll()

                        // 媒体流 接口内验证
                        .requestMatchers("/api/files/preview/media/**").permitAll()
                        // 其他所有请求需要认证
                        .anyRequest().authenticated()
                )
                // 配置异常处理
                .exceptionHandling(ex -> ex.authenticationEntryPoint(jwtAuthenticationEntryPoint))
                // 配置会话管理（无状态）
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        // 添加 JWT 过滤器
        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
