package com.homevault.service;

import com.homevault.dto.CreateUserRequest;
import com.homevault.dto.UpdateProfileRequest;
import com.homevault.dto.UserResponse;
import com.homevault.dto.UserStatsResponse;
import com.homevault.entity.UserEntity;
import com.homevault.repository.FileMetadataRepository;
import com.homevault.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final FileMetadataRepository fileMetadataRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository,
                       FileMetadataRepository fileMetadataRepository,
                       PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.fileMetadataRepository = fileMetadataRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        if (userRepository.existsByUsername(request.username())) {
            throw new IllegalArgumentException("Username already exists: " + request.username());
        }

        UserEntity user = new UserEntity();
        user.setName(request.name());
        user.setUsername(request.username());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(request.role());

        UserEntity saved = userRepository.save(user);
        log.info("Created user: {} with role {}", saved.getUsername(), saved.getRole());
        return UserResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> findAll() {
        return userRepository.findAll().stream()
                .map(UserResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<UserResponse> findById(String id) {
        return userRepository.findById(id).map(UserResponse::from);
    }

    @Transactional(readOnly = true)
    public Optional<UserEntity> findEntityByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    @Transactional
    public void deleteUser(String id, String requestingUsername) {
        UserEntity user = userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + id));

        if (user.getUsername().equals(requestingUsername)) {
            throw new IllegalStateException("Cannot delete your own account");
        }

        userRepository.deleteById(id);
        log.info("Deleted user: {}", user.getUsername());
    }

    @Transactional(readOnly = true)
    public UserStatsResponse getStats(String userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));

        String username = user.getUsername();
        long fileCount = fileMetadataRepository.countByOwnerUsername(username);
        long totalSizeBytes = fileMetadataRepository.sumSizeByOwnerUsername(username);
        var lastActivity = fileMetadataRepository.findLastActivityByOwnerUsername(username).orElse(null);

        return new UserStatsResponse(fileCount, totalSizeBytes, lastActivity);
    }

    @Transactional
    public UserResponse updateProfile(String username, UpdateProfileRequest request) {
        UserEntity user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + username));

        if (request.name() != null && !request.name().isBlank()) {
            user.setName(request.name());
        }
        if (request.password() != null && !request.password().isBlank()) {
            user.setPassword(passwordEncoder.encode(request.password()));
        }

        UserEntity saved = userRepository.save(user);
        log.info("Updated profile for user: {}", saved.getUsername());
        return UserResponse.from(saved);
    }
}
