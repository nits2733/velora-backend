package com.velora.backend.security;

import com.velora.backend.entity.user.User;
import com.velora.backend.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        // Loads the staff permissions too: every request's authorities are rebuilt from here, so a permission
        // revoked in the database stops working on the very next request, not when the token expires.
        User user = userRepository.findWithPermissionsByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("No user found with email: " + email));
        return UserPrincipal.fromEntity(user);
    }
}
