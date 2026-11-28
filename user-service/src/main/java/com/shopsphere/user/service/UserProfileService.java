package com.shopsphere.user.service;

import com.shopsphere.common.security.JwtPrincipal;
import com.shopsphere.user.api.UserProfileResponse;
import com.shopsphere.user.domain.UserAccount;
import com.shopsphere.user.repo.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserProfileService {

    private final UserRepository userRepository;

    public UserProfileService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public UserProfileResponse getCurrentUser(JwtPrincipal principal) {

        UserAccount user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User account not found"
                ));

        return new UserProfileResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.isEmailVerified(),
                user.isPhoneVerified(),
                user.getRole()
        );
    }
}