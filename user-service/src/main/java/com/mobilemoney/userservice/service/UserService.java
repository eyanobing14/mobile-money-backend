package com.mobilemoney.userservice.service;

import com.mobilemoney.userservice.dto.*;
import com.mobilemoney.userservice.entity.*;
import com.mobilemoney.userservice.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final ClientRepository clientRepository;
    private final AgentRepository agentRepository;
    private final MarchandRepository marchandRepository;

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

    // NOUVELLE LOGIQUE : Recherche par code métier
    @Transactional(readOnly = true)
    public UserProfileResponse getClientByCode(String codeClient) {
        log.info("🔍 DEBUT Recherche client par code: {}", codeClient);

        try {
            // 1. Chercher le Client par son code
            log.info("🔍 Étape 1: Recherche dans ClientRepository...");
            Optional<Client> clientOpt = clientRepository.findByCodeClient(codeClient);

            if (clientOpt.isEmpty()) {
                log.error("❌ Client non trouvé avec le code: {}", codeClient);
                throw new UserNotFoundException("Client non trouvé avec le code: " + codeClient);
            }

            Client client = clientOpt.get();
            log.info("✅ Client trouvé: ID={}, Code={}", client.getIdClient(), codeClient);

            // 2. Chercher le User correspondant via l'ID partagé
            log.info("🔍 Étape 2: Recherche User avec ID: {}", client.getIdClient());
            Optional<User> userOpt = userRepository.findByIdWithClient(client.getIdClient());

            if (userOpt.isEmpty()) {
                log.error("❌ User non trouvé pour le client ID: {}", client.getIdClient());
                throw new UserNotFoundException("Utilisateur non trouvé pour le client: " + codeClient);
            }

            User user = userOpt.get();
            log.info("✅ User trouvé: ID={}, Username={}, Role={}",
                    user.getIdUser(), user.getUsername(), user.getRole());

            // 3. Mapping vers la réponse
            log.info("🔍 Étape 3: Mapping vers UserProfileResponse...");
            UserProfileResponse response = mapToUserProfileResponse(user);
            log.info("✅ RECHERCHE RÉUSSIE pour client: {}", codeClient);

            return response;

        } catch (Exception e) {
            log.error("❌ ERREUR CRITIQUE dans getClientByCode: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getAgentByCode(String codeAgent) {
        log.info("🔍 Recherche agent par code: {}", codeAgent);

        Agent agent = agentRepository.findByCodeAgent(codeAgent)
                .orElseThrow(() -> new UserNotFoundException("Agent non trouvé avec le code: " + codeAgent));

        User user = userRepository.findById(agent.getIdAgent())
                .orElseThrow(() -> new UserNotFoundException("Utilisateur non trouvé pour l'agent: " + codeAgent));

        log.info("✅ Agent trouvé: {} -> User ID: {}", codeAgent, user.getIdUser());
        return mapToUserProfileResponse(user);
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getMarchandByCode(String codeMarchand) {
        log.info("🔍 Recherche marchand par code: {}", codeMarchand);

        Marchand marchand = marchandRepository.findByCodeMarchand(codeMarchand)
                .orElseThrow(() -> new UserNotFoundException("Marchand non trouvé avec le code: " + codeMarchand));

        User user = userRepository.findById(marchand.getIdMarchand())
                .orElseThrow(() -> new UserNotFoundException("Utilisateur non trouvé pour le marchand: " + codeMarchand));

        log.info("✅ Marchand trouvé: {} -> User ID: {}", codeMarchand, user.getIdUser());
        return mapToUserProfileResponse(user);
    }

    // MÉTHODES EXISTANTES (inchangées)
    @Transactional(readOnly = true)
    public UserProfileResponse getMyProfile(Long userId) {
        User user = findUserByIdWithRoleData(userId);
        return mapToUserProfileResponse(user);
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getUserById(Long targetUserId, Long requesterId) {
        User requester = findUserById(requesterId);
        validateAdminAccess(requester);
        User user = findUserByIdWithRoleData(targetUserId);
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

        updateRoleSpecificCodes(user, request);
        user.setUpdatedAt(LocalDateTime.now());
        User savedUser = userRepository.save(user);
        return mapToUserProfileResponse(savedUser);
    }

    public Map<String, Object> toggleUserStatus(Long targetUserId, Boolean isActive, Long requesterId) {
        User requester = findUserById(requesterId);
        validateStatusChangePermission(targetUserId, requester);

        User targetUser = findUserById(targetUserId);
        targetUser.setIsActive(isActive);
        targetUser.setUpdatedAt(LocalDateTime.now());
        userRepository.save(targetUser);

        return Map.of(
                "id_user", targetUser.getIdUser(),
                "is_active", targetUser.getIsActive(),
                "message", String.format("Utilisateur %s avec succès", isActive ? "activé" : "désactivé")
        );
    }

    // MÉTHODES PRIVÉES (inchangées)
    private User findUserById(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("Utilisateur non trouvé avec l'ID: " + userId));
    }

    private User findUserByIdWithRoleData(Long userId) {
        User user = findUserById(userId);
        // Chargement sélectif basé sur le rôle (inchangé)
        switch (user.getRole()) {
            case "client":
                if (user.getClient() != null) user.getClient().getCodeClient();
                break;
            case "marchand":
                if (user.getMarchand() != null) user.getMarchand().getCodeMarchand();
                break;
            case "agent":
                if (user.getAgent() != null) user.getAgent().getCodeAgent();
                break;
            case "admin":
                if (user.getAdmin() != null) user.getAdmin().getRegion();
                break;
            case "super_admin":
                if (user.getSuperAdmin() != null) user.getSuperAdmin().getGlobalAccess();
                break;
        }
        return user;
    }

    private void updateRoleSpecificCodes(User user, UpdateProfileRequest request) {
        switch (user.getRole()) {
            case "client":
                if (user.getClient() != null && request.codeClient() != null && !request.codeClient().isBlank()) {
                    user.getClient().setCodeClient(request.codeClient());
                }
                break;
            case "marchand":
                if (user.getMarchand() != null) {
                    if (request.codeMarchand() != null && !request.codeMarchand().isBlank()) {
                        user.getMarchand().setCodeMarchand(request.codeMarchand());
                    }
                    if (request.businessName() != null && !request.businessName().isBlank()) {
                        user.getMarchand().setBusinessName(request.businessName());
                    }
                }
                break;
            case "agent":
                if (user.getAgent() != null) {
                    if (request.codeAgent() != null && !request.codeAgent().isBlank()) {
                        user.getAgent().setCodeAgent(request.codeAgent());
                    }
                    if (request.location() != null && !request.location().isBlank()) {
                        user.getAgent().setLocation(request.location());
                    }
                }
                break;
        }
    }

    private String hashSensitiveCode(String code) {
        if (code == null || code.isBlank()) return null;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(code.getBytes());
            return Base64.getEncoder().encodeToString(hash).substring(0, 10) + "***";
        } catch (Exception e) {
            return "HASH_ERROR";
        }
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
                user.getClient() != null ? new ClientInfo(hashSensitiveCode(user.getClient().getCodeClient())) : null,
                user.getMarchand() != null ? new MarchandInfo(
                        hashSensitiveCode(user.getMarchand().getCodeMarchand()),
                        user.getMarchand().getBusinessName()
                ) : null,
                user.getAgent() != null ? new AgentInfo(
                        hashSensitiveCode(user.getAgent().getCodeAgent()),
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