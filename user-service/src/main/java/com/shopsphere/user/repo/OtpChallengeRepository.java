package com.shopsphere.user.repo;
import com.shopsphere.user.domain.OtpChallenge; import org.springframework.data.jpa.repository.JpaRepository; import org.springframework.data.jpa.repository.Lock; import jakarta.persistence.LockModeType; import java.util.Optional;
public interface OtpChallengeRepository extends JpaRepository<OtpChallenge,String>{@Lock(LockModeType.PESSIMISTIC_WRITE) Optional<OtpChallenge> findTopByDestinationAndPurposeOrderByCreatedAtDesc(String destination,String purpose);}
