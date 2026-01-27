package com.mobilemoney.userservice.service;

import com.mobilemoney.userservice.dto.*;
import com.mobilemoney.userservice.entity.*;
import com.mobilemoney.userservice.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final ClientRepository clientRepository;
    private final AgentRepository agentRepository;
    private final MarchandRepository marchandRepository;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    // Exceptions
    public static class UserNotFoundException extends RuntimeException {
        public UserNotFoundException(String message) { super(message); }
    }

    public static class RoleInfoNotFoundException extends RuntimeException {
        public RoleInfoNotFoundException(String message) { super(message); }
    }

    public static class ConflictException extends RuntimeException {
        public ConflictException(String message) { super(message); }
    }

    public static class AccessDeniedException extends RuntimeException {
        public AccessDeniedException(String message) { super(message); }
    }

    // === FONCTIONNALITÉS EXISTANTES (qui marchaient) ===

    @Transactional(readOnly = true)
    public UserProfileResponse getMyProfile(Long userId) {
        User user = findUserById(userId);
        return mapToUserProfileResponse(user);
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getUserById(Long targetUserId, Long requesterId) {
        User requester = findUserById(requesterId);
        validateAdminAccess(requester);
        User user = findUserById(targetUserId);
        return mapToUserProfileResponse(user);
    }

    public UserProfileResponse updateMyProfile(Long userId, UpdateProfileRequest request) {
        User user = findUserById(userId);

        // Validation unicité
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

        // Mise à jour des données métier
        updateRoleSpecificData(userId, user.getRole(), request);

        User savedUser = userRepository.save(user);
        return mapToUserProfileResponse(savedUser);
    }

    @Transactional(readOnly = true)
    public UserListResponse getUserList(String search, String status, int page, int size, String sort, Long requesterId) {
        // Verify requester is admin
        User requester = findUserById(requesterId);
        validateAdminAccess(requester);

        // Parse sort parameter (format: "field,direction")
        String[] sortParams = sort.split(",");
        String sortField = sortParams[0];
        Sort.Direction sortDirection = sortParams.length > 1 && "desc".equalsIgnoreCase(sortParams[1]) 
            ? Sort.Direction.DESC 
            : Sort.Direction.ASC;

        // Create pageable with sorting
        Pageable pageable = PageRequest.of(
            page, 
            size, 
            Sort.by(sortDirection, sortField)
        );

        // Convert status string to Boolean (null if not specified or invalid)
        Boolean activeStatus = null;
        if ("ACTIVE".equalsIgnoreCase(status)) {
            activeStatus = true;
        } else if ("INACTIVE".equalsIgnoreCase(status)) {
            activeStatus = false;
        }

        // Search users based on parameters
        Page<User> usersPage;
        if (search != null && !search.trim().isEmpty()) {
            // Search with query and optional status filter
            usersPage = userRepository.searchUsers(
                search.trim(),
                activeStatus,
                pageable
            );
        } else if (activeStatus != null) {
            // Filter by status only
            usersPage = userRepository.findByIsActive(activeStatus, pageable);
        } else {
            // Get all users
            usersPage = userRepository.findAll(pageable);
        }

        // Map to DTOs
        List<UserProfileResponse> userResponses = usersPage.getContent().stream()
            .map(this::mapToUserProfileResponse)
            .collect(Collectors.toList());

        // Create response
        return new UserListResponse(
            userResponses,
            usersPage.getNumber(),
            usersPage.getTotalElements(),
            usersPage.getTotalPages(),
            usersPage.getSize()
        );
    }

    public Map<String, Object> updateUserStatus(Long targetUserId, Boolean isActive, Long requesterId) {
        User requester = findUserById(requesterId);
        validateAdminAccess(requester);

        User targetUser = findUserById(targetUserId);
        targetUser.setIsActive(isActive);
        userRepository.save(targetUser);

        return Map.of(
                "id_user", targetUser.getIdUser(),
                "is_active", targetUser.getIsActive(),
                "message", String.format("Utilisateur %s avec succès", isActive ? "activé" : "désactivé")
        );
    }

    // === NOUVELLES FONCTIONNALITÉS ===

    // 5. Admin peut modifier le status d'un agent
    public Map<String, Object> updateAgentStatus(Long agentId, String status, Long requesterId) {
        User requester = findUserById(requesterId);
        validateAdminAccess(requester);

        Agent agent = agentRepository.findById(agentId)
                .orElseThrow(() -> new UserNotFoundException("Agent non trouvé avec l'ID: " + agentId));

        agent.setStatus(status);
        agentRepository.save(agent);

        return Map.of(
                "id_agent", agent.getIdAgent(),
                "status", agent.getStatus(),
                "message", "Statut de l'agent mis à jour avec succès"
        );
    }

    // 6. Récupération d'informations par code_role pour services externes
    // Dans UserService.java

    @Transactional(readOnly = true)
    public RoleInfoResponse getRoleInfoByCode(String code, String roleType, Long requesterId) {
        // Valider que le requester existe et est actif
        User requester = findUserById(requesterId);
        if (!requester.getIsActive()) {
            throw new AccessDeniedException("Votre compte est désactivé");
        }

        return switch (roleType.toLowerCase()) {
            case "client" -> getClientInfoByCode(code);
            case "agent" -> getAgentInfoByCode(code);
            case "marchand" -> getMarchandInfoByCode(code);
            default -> throw new RoleInfoNotFoundException("Type de rôle non supporté: " + roleType);
        };
    }

    // === MÉTHODES PRIVÉES ===

    private User findUserById(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("Utilisateur non trouvé avec l'ID: " + userId));
    }

    private void updateRoleSpecificData(Long userId, String role, UpdateProfileRequest request) {
        switch (role) {
            case "client":
                Client client = clientRepository.findById(userId).orElse(null);
                if (client != null && request.codeClient() != null && !request.codeClient().isBlank()) {
                    client.setCodeClient(request.codeClient());
                    clientRepository.save(client);
                }
                break;

            case "marchand":
                Marchand marchand = marchandRepository.findById(userId).orElse(null);
                if (marchand != null) {
                    if (request.codeMarchand() != null && !request.codeMarchand().isBlank()) {
                        marchand.setCodeMarchand(request.codeMarchand());
                    }
                    if (request.businessName() != null && !request.businessName().isBlank()) {
                        marchand.setBusinessName(request.businessName());
                    }
                    marchandRepository.save(marchand);
                }
                break;

            case "agent":
                Agent agent = agentRepository.findById(userId).orElse(null);
                if (agent != null) {
                    if (request.codeAgent() != null && !request.codeAgent().isBlank()) {
                        agent.setCodeAgent(request.codeAgent());
                    }
                    if (request.location() != null && !request.location().isBlank()) {
                        agent.setLocation(request.location());
                    }
                    agentRepository.save(agent);
                }
                break;
        }
    }

    private RoleInfoResponse getClientInfoByCode(String codeClient) {
        Client client = clientRepository.findByCodeClient(codeClient)
                .orElseThrow(() -> new RoleInfoNotFoundException("Client non trouvé avec le code: " + codeClient));

        User user = userRepository.findById(client.getIdClient())
                .orElseThrow(() -> new RoleInfoNotFoundException("Utilisateur non trouvé pour le client"));

        return new RoleInfoResponse(
                user.getIdUser(),
                user.getPhone(),
                user.getUsername(),
                user.getRole(),
                user.getIsActive()
        );
    }

    private RoleInfoResponse getAgentInfoByCode(String codeAgent) {
        Agent agent = agentRepository.findByCodeAgent(codeAgent)
                .orElseThrow(() -> new RoleInfoNotFoundException("Agent non trouvé avec le code: " + codeAgent));

        User user = userRepository.findById(agent.getIdAgent())
                .orElseThrow(() -> new RoleInfoNotFoundException("Utilisateur non trouvé pour l'agent"));

        return new RoleInfoResponse(
                user.getIdUser(),
                user.getPhone(),
                user.getUsername(),
                user.getRole(),
                user.getIsActive()
        );
    }

    private RoleInfoResponse getMarchandInfoByCode(String codeMarchand) {
        Marchand marchand = marchandRepository.findByCodeMarchand(codeMarchand)
                .orElseThrow(() -> new RoleInfoNotFoundException("Marchand non trouvé avec le code: " + codeMarchand));

        User user = userRepository.findById(marchand.getIdMarchand())
                .orElseThrow(() -> new RoleInfoNotFoundException("Utilisateur non trouvé pour le marchand"));

        return new RoleInfoResponse(
                user.getIdUser(),
                user.getPhone(),
                user.getUsername(),
                user.getRole(),
                user.getIsActive()
        );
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
                user.getUpdatedAt(),
                user.getPinHash()
        );
    }

    private void validateAdminAccess(User user) {
        if (!List.of("admin", "super_admin").contains(user.getRole())) {
            throw new AccessDeniedException("Accès réservé aux administrateurs");
        }
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getUserByIdInternal(Long userId) {
        User user = findUserById(userId);
        return mapToUserProfileResponse(user);
    }

    public boolean validateUserPIN(Long userId, String pin) {
        User user = findUserById(userId);

        if (pin == null || pin.trim().isEmpty()) {
            throw new InvalidPINException("PIN non fourni");
        }

        if (user.getPinHash() == null || user.getPinHash().trim().isEmpty()) {
            throw new InvalidPINException("PIN non configuré");
        }

        // ✅ CORRECTION: Utiliser BCrypt pour comparer le hash
        boolean isValid = passwordEncoder.matches(pin, user.getPinHash());

        if (!isValid) {
            log.warn("❌ PIN invalide pour l'utilisateur: {}", userId);
            throw new InvalidPINException("PIN invalide");
        }

        log.info("✅ PIN validé avec succès pour l'utilisateur: {}", userId);
        return true;
    }
    // ✅ NOUVELLE MÉTHODE: Hasher un PIN (pour création/modification)
    public String hashPIN(String pin) {
        return passwordEncoder.encode(pin);
    }


    // Dans UserService.java - Ajoutez cette exception
    public static class InvalidPINException extends RuntimeException {
        public InvalidPINException(String message) { super(message); }
    }
}