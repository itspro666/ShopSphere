package com.shopsphere.user.repo;

import com.shopsphere.user.domain.PendingRegistration; import org.springframework.data.jpa.repository.JpaRepository;

public interface PendingRegistrationRepository extends JpaRepository<PendingRegistration,String>{

}
