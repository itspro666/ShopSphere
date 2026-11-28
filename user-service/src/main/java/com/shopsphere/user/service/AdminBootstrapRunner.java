package com.shopsphere.user.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("admin-bootstrap")
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AdminBootstrapService bootstrapService;
    private final boolean enabled;
    private final String email;
    private final String token;
    private final String tokenSha256;

    public AdminBootstrapRunner(
            AdminBootstrapService bootstrapService,
            @Value("${app.admin-bootstrap.enabled:false}") boolean enabled,
            @Value("${app.admin-bootstrap.email:}") String email,
            @Value("${app.admin-bootstrap.token:}") String token,
            @Value("${app.admin-bootstrap.token-sha256:}") String tokenSha256) {
        this.bootstrapService = bootstrapService;
        this.enabled = enabled;
        this.email = email;
        this.token = token;
        this.tokenSha256 = tokenSha256;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            throw new IllegalStateException(
                    "Admin bootstrap profile requires ADMIN_BOOTSTRAP_ENABLED=true");
        }

        bootstrapService.provisionInitialAdmin(email, token, tokenSha256);
        log.info("Initial ShopSphere admin provisioning succeeded. Sign in again to obtain a fresh ADMIN access token.");
    }
}
