package com.shopsphere.user;

import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Profiles;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "com.shopsphere")
@EntityScan(basePackages = {
        "com.shopsphere.user",
        "com.shopsphere.common.outbox"
})
@EnableJpaRepositories(basePackages = {
        "com.shopsphere.user",
        "com.shopsphere.common.outbox"
})
@EnableScheduling
public class UserServiceApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(UserServiceApplication.class, args);
        if (context.getEnvironment().acceptsProfiles(Profiles.of("admin-bootstrap"))) {
            System.exit(SpringApplication.exit(context));
        }
    }

}
