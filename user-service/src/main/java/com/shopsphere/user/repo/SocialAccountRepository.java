package com.shopsphere.user.repo;

import com.shopsphere.user.domain.SocialAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface SocialAccountRepository extends JpaRepository<SocialAccount, String> {
    Optional<SocialAccount> findByProviderAndProviderSubject(String provider, String providerSubject);
}
