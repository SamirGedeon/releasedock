package com.samirgedeon.releasedock;

import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

@Configuration
public class SecurityConfig {
  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  UserDetailsService users(JdbcTemplate db) {
    return email ->
        db
            .query(
                "SELECT email,password_hash FROM accounts WHERE email=?",
                (rs, n) ->
                    User.withUsername(rs.getString("email"))
                        .password(rs.getString("password_hash"))
                        .roles("USER")
                        .build(),
                email.toLowerCase(Locale.ROOT))
            .stream()
            .findFirst()
            .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials."));
  }

  @Bean
  AuthenticationManager authenticationManager(UserDetailsService users, PasswordEncoder encoder) {
    DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
    provider.setPasswordEncoder(encoder);
    return new ProviderManager(provider);
  }

  @Bean
  HttpSessionSecurityContextRepository contextRepository() {
    return new HttpSessionSecurityContextRepository();
  }

  @Bean
  HttpSessionCsrfTokenRepository csrfRepository() {
    return new HttpSessionCsrfTokenRepository();
  }

  @Bean
  SecurityFilterChain security(
      HttpSecurity http,
      HttpSessionSecurityContextRepository contexts,
      HttpSessionCsrfTokenRepository tokens)
      throws Exception {
    http.authorizeHttpRequests(
        a ->
            a.requestMatchers(
                    "/",
                    "/index.html",
                    "/app.js",
                    "/app.css",
                    "/api/session",
                    "/api/auth/**",
                    "/api/health",
                    "/error")
                .permitAll()
                .anyRequest()
                .authenticated());
    http.csrf(c -> c.csrfTokenRepository(tokens));
    http.securityContext(c -> c.securityContextRepository(contexts));
    http.formLogin(f -> f.disable()).httpBasic(b -> b.disable());
    http.exceptionHandling(
        e ->
            e.authenticationEntryPoint(
                    (request, response, error) -> json(response, 401, "Please sign in."))
                .accessDeniedHandler(
                    (request, response, error) ->
                        json(
                            response,
                            403,
                            "Access denied or session token expired. Reload this page.")));
    http.logout(
        l ->
            l.logoutUrl("/api/logout")
                .logoutSuccessHandler(
                    (request, response, authentication) -> {
                      response.setContentType("application/json");
                      response.getWriter().write("{\"ok\":true}");
                    }));
    http.headers(
        h ->
            h.contentSecurityPolicy(
                c ->
                    c.policyDirectives(
                        "default-src 'self'; script-src 'self'; style-src 'self'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'")));
    return http.build();
  }

  private static void json(HttpServletResponse response, int status, String message)
      throws java.io.IOException {
    response.setStatus(status);
    response.setContentType("application/json");
    response.getWriter().write("{\"message\":\"" + message + "\"}");
  }
}
