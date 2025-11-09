package com.mobilemoney.userservice.repository;

import com.mobilemoney.userservice.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByPhone(String phone);
    Optional<User> findByUsername(String username);
    Optional<User> findByEmail(String email);

    boolean existsByPhoneAndIdUserNot(String phone, Long idUser);
    boolean existsByUsernameAndIdUserNot(String username, Long idUser);
    boolean existsByEmailAndIdUserNot(String email, Long idUser);

    @Query("SELECT u FROM User u WHERE " +
            "LOWER(u.phone) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
            "LOWER(u.username) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
            "LOWER(u.email) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
            "EXISTS (SELECT c FROM Client c WHERE c.user = u AND LOWER(c.codeClient) LIKE LOWER(CONCAT('%', :query, '%'))) OR " +
            "EXISTS (SELECT m FROM Marchand m WHERE m.user = u AND LOWER(m.codeMarchand) LIKE LOWER(CONCAT('%', :query, '%'))) OR " +
            "EXISTS (SELECT a FROM Agent a WHERE a.user = u AND LOWER(a.codeAgent) LIKE LOWER(CONCAT('%', :query, '%')))")
    Page<User> searchUsers(@Param("query") String query, Pageable pageable);

    @Query("SELECT u FROM User u WHERE " +
            "(:role IS NULL OR u.role = :role) AND " +
            "(LOWER(u.phone) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
            "LOWER(u.username) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
            "LOWER(u.email) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
            "EXISTS (SELECT c FROM Client c WHERE c.user = u AND LOWER(c.codeClient) LIKE LOWER(CONCAT('%', :query, '%'))) OR " +
            "EXISTS (SELECT m FROM Marchand m WHERE m.user = u AND LOWER(m.codeMarchand) LIKE LOWER(CONCAT('%', :query, '%'))) OR " +
            "EXISTS (SELECT a FROM Agent a WHERE a.user = u AND LOWER(a.codeAgent) LIKE LOWER(CONCAT('%', :query, '%'))))")
    Page<User> searchUsersByRole(@Param("query") String query, @Param("role") String role, Pageable pageable);
}