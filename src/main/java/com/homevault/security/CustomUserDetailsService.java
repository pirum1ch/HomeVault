package com.homevault.security;

import com.homevault.entity.UserEntity;
import com.homevault.repository.UserRepository;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        UserEntity entity = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));

        if (!entity.isEnabled()) {
            throw new UsernameNotFoundException("User is disabled: " + username);
        }

        String roleAuthority = "ROLE_" + entity.getRole().name();
        return new User(
                entity.getUsername(),
                entity.getPassword(),
                List.of(new SimpleGrantedAuthority(roleAuthority))
        );
    }
}
