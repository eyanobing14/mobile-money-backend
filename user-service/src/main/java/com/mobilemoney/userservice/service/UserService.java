package com.mobilemoney.userservice.service;

import com.mobilemoney.userservice.dto.*;
import com.mobilemoney.userservice.entity.User;
import com.mobilemoney.userservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@Transactional
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    // Exceptions internes au service
    public static class UserNotFoundException extends RuntimeException {
        public UserNotFoundException(String message) { super(message); }
    }

    public static class ConflictException extends RuntimeException {
        public ConflictException(String message) { super(message); }
    }

    public static class AccessDeniedException extends RuntimeException {
        public AccessDeniedException(String message) { super(message); }
    }

    public UserProfileResponse getMyProfile(Long userId) {
        User user = findUserById(userId);
        return mapToUserProfileResponse(user);
    }

    public UserProfileResponse getUserById(Long targetUserId, User requester) {
        validateAdminAccess(requester);
        User user = findUserById(targetUserId);
        return mapToUserProfileResponse(user);
    }

    public UserProfileResponse updateMyProfile(Long userId, UpdateProfileRequest request) {
        User user = findUserById(userId);

        if (request.phone() != null && !request.phone().equals(user.getPhone())) {
            if (userRepository.existsByPhoneAndIdUserNot(request.phone(), userId)) {
                throw new ConflictException("Ce numéro de téléphone est déjà utilisé");
            }
            user.setPhone(request.phone());
        }

        if (request.username() != null && !request.username().equals(user.getUsername())) {
            if (userRepository.existsByUsernameAndIdUserNot(request.username(), userId)) {
                throw new ConflictException("Ce nom d'utilisateur est déjà utilisé");
            }
            user.setUsername(request.username());
        }

        if (request.email() != null && !request.email().equals(user.getEmail())) {
            if (userRepository.existsByEmailAndIdUserNot(request.email(), userId)) {
                throw new ConflictException("Cet email est déjà utilisé");
            }
            user.setEmail(request.email());
        }

        user.setUpdatedAt(LocalDateTime.now());
        User savedUser = userRepository.save(user);
        return mapToUserProfileResponse(savedUser);
    }

    public UserSearchResponse searchUsers(String query, String role, int page, int size, User requester) {
        validateAdminAccess(requester);

        Pageable pageable = PageRequest.of(page - 1, size, Sort.by("createdAt").descending());
        Page<User> usersPage = (role != null)
                ? userRepository.searchUsersByRole(query, role, pageable)
                : userRepository.searchUsers(query, pageable);

        List<UserProfileResponse> userProfiles = usersPage.getContent()
                .stream()
                .map(this::mapToUserProfileResponse)
                .toList();

        PaginationInfo pagination = new PaginationInfo(
                page,
                size,
                usersPage.getTotalElements(),
                usersPage.getTotalPages()
        );

        return new UserSearchResponse(userProfiles, pagination);
    }

    public Map<String, Object> toggleUserStatus(Long targetUserId, Boolean isActive, User requester) {
        validateStatusChangePermission(targetUserId, requester);

        User targetUser = findUserById(targetUserId);
        targetUser.setIsActive(isActive);
        targetUser.setUpdatedAt(LocalDateTime.now());
        userRepository.save(targetUser);

        return Map.of(
                "id_user", targetUser.getIdUser(),
                "is_active", targetUser.getIsActive(),
                "message", String.format("Utilisateur %s avec succès",
                        isActive ? "activé" : "désactivé")
        );
    }

    private User findUserById(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("Utilisateur non trouvé avec l'ID: " + userId));
    }

    private UserProfileResponse mapToUserProfileResponse(User user) {
        return new UserProfileResponse(
                user.getIdUser(),
                user.getPhone(),
                user.getUsername(),
                user.getEmail(),
                user.getRole(),
                user.getIsActive(),
                user.getCreatedAt(),
                user.getLastLogin(),
                user.getClient() != null ? new ClientInfo(user.getClient().getCodeClient()) : null,
                user.getMarchand() != null ? new MarchandInfo(user.getMarchand().getCodeMarchand(), user.getMarchand().getBusinessName()) : null,
                user.getAgent() != null ? new AgentInfo(
                        user.getAgent().getCodeAgent(),
                        user.getAgent().getLocation(),
                        user.getAgent().getTotalCommissionEarned(),
                        user.getAgent().getStatus()
                ) : null,
                user.getAdmin() != null ? new AdminInfo(user.getAdmin().getRegion(), user.getAdmin().getZone()) : null,
                user.getSuperAdmin() != null ? new SuperAdminInfo(user.getSuperAdmin().getGlobalAccess()) : null
        );
    }

    private void validateAdminAccess(User user) {
        if (!List.of("admin", "super_admin").contains(user.getRole())) {
            throw new AccessDeniedException("Accès réservé aux administrateurs");
        }
    }

    private void validateStatusChangePermission(Long targetUserId, User requester) {
        validateAdminAccess(requester);

        User targetUser = findUserById(targetUserId);

        if (requester.getRole().equals("super_admin") && targetUser.getRole().equals("super_admin")) {
            throw new AccessDeniedException("Un super_admin ne peut pas désactiver un autre super_admin");
        }

        if (requester.getRole().equals("admin") &&
                !List.of("client", "marchand", "agent").contains(targetUser.getRole())) {
            throw new AccessDeniedException("Vous ne pouvez gérer que les clients, marchands et agents");
        }
    }
}