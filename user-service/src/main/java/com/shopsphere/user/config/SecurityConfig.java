package com.shopsphere.user.config;

import com.shopsphere.common.security.JwtAuthenticationFilter;
import com.shopsphere.user.service.OAuth2LoginFailureHandler;
import com.shopsphere.user.service.OAuth2LoginSuccessHandler;
import com.shopsphere.user.service.ShopSphereOAuth2UserService;
import com.shopsphere.user.service.ShopSphereOidcUserService;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.NullSecurityContextRepository;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain security(
            HttpSecurity http,
            JwtAuthenticationFilter jwt,
            ShopSphereOAuth2UserService oauth2UserService,
            ShopSphereOidcUserService oidcUserService,
            OAuth2LoginSuccessHandler successHandler,
            OAuth2LoginFailureHandler failureHandler,
            OAuth2AuthorizationRequestResolver authorizationRequestResolver) throws Exception {

        http
                .csrf(csrf -> csrf.disable())
                // OAuth2 needs a short-lived session for the state/authorization request.
                // The application SecurityContext itself remains stateless and JWT-based.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .securityContext(context -> context.securityContextRepository(new NullSecurityContextRepository()))
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .exceptionHandling(ex -> ex.authenticationEntryPoint(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/actuator/health/**",
                                "/actuator/info",
                                "/actuator/prometheus",
                                "/actuator/metrics/**",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/oauth2/**",
                                "/login/oauth2/**",
                                "/api/auth/health",
                                "/api/auth/register/**",
                                "/api/auth/login",
                                "/api/auth/password/forgot/**",
                                "/api/auth/oauth/providers",
                                "/api/auth/oauth/exchange",
                                "/api/auth/admin-mfa/enroll/start",
                                "/api/auth/admin-mfa/enroll/confirm",
                                "/api/auth/admin-mfa/challenge",
                                "/api/auth/admin-mfa/replacement/enroll/start",
                                "/api/auth/admin-mfa/replacement/confirm",
                                "/api/webhooks/whatsapp"
                        ).permitAll()
                        // Recovery-code regeneration is available only after full admin MFA.
                        .requestMatchers(
                                "/api/auth/admin-mfa/recovery-codes/regenerate",
                                "/api/auth/admin-mfa/replacement/start",
                                "/api/auth/admin-mfa/operator-recovery/**"
                        ).hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2Login(oauth2 -> oauth2
                        .authorizationEndpoint(endpoint -> endpoint
                                .authorizationRequestResolver(authorizationRequestResolver))
                        .userInfoEndpoint(userInfo -> userInfo
                                .userService(oauth2UserService)
                                .oidcUserService(oidcUserService))
                        .successHandler(successHandler)
                        .failureHandler(failureHandler))
                .addFilterBefore(jwt, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
