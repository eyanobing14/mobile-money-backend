package com.mobilemoney.userservice.repository;

import com.mobilemoney.userservice.entity.Marchand;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MarchandRepository extends JpaRepository<Marchand, Long> {
    Optional<Marchand> findByCodeMarchand(String codeMarchand);
}