package com.mobilemoney.walletservice.repository;

import com.mobilemoney.walletservice.entity.Transaction;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class TransactionRepositoryImpl implements TransactionRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<Transaction> findAllWithFilters(
            String type, String status, Long agentId,
            LocalDateTime startDate, LocalDateTime endDate,
            BigDecimal minAmount, BigDecimal maxAmount, Pageable pageable) {

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Transaction> query = cb.createQuery(Transaction.class);
        Root<Transaction> transaction = query.from(Transaction.class);

        List<Predicate> predicates = buildPredicates(cb, transaction, type, status, agentId,
                startDate, endDate, minAmount, maxAmount);

        query.where(predicates.toArray(new Predicate[0]));
        query.orderBy(cb.desc(transaction.get("date")));

        // Query pour les résultats
        TypedQuery<Transaction> typedQuery = entityManager.createQuery(query);

        // Gestion de la pagination
        if (pageable.isPaged()) {
            typedQuery.setFirstResult((int) pageable.getOffset());
            typedQuery.setMaxResults(pageable.getPageSize());
        }
        // Si non paginé (Unpaged), on ne met pas de limite

        List<Transaction> result = typedQuery.getResultList();

        // Query pour le count
        long total = countAllWithFilters(type, status, agentId, startDate, endDate, minAmount, maxAmount);

        return new PageImpl<>(result, pageable, total);
    }

    @Override
    public long countAllWithFilters(
            String type, String status, Long agentId,
            LocalDateTime startDate, LocalDateTime endDate,
            BigDecimal minAmount, BigDecimal maxAmount) {

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<Transaction> transaction = countQuery.from(Transaction.class);

        List<Predicate> predicates = buildPredicates(cb, transaction, type, status, agentId,
                startDate, endDate, minAmount, maxAmount);

        countQuery.select(cb.count(transaction));
        countQuery.where(predicates.toArray(new Predicate[0]));

        return entityManager.createQuery(countQuery).getSingleResult();
    }

    // Nouvelle méthode pour les exports (sans pagination)
    @Override
    public List<Transaction> findAllWithFiltersForExport(
            String type, String status, Long agentId,
            LocalDateTime startDate, LocalDateTime endDate,
            BigDecimal minAmount, BigDecimal maxAmount) {

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Transaction> query = cb.createQuery(Transaction.class);
        Root<Transaction> transaction = query.from(Transaction.class);

        List<Predicate> predicates = buildPredicates(cb, transaction, type, status, agentId,
                startDate, endDate, minAmount, maxAmount);

        query.where(predicates.toArray(new Predicate[0]));
        query.orderBy(cb.desc(transaction.get("date")));

        return entityManager.createQuery(query).getResultList();
    }

    private List<Predicate> buildPredicates(CriteriaBuilder cb, Root<Transaction> transaction,
                                            String type, String status, Long agentId,
                                            LocalDateTime startDate, LocalDateTime endDate,
                                            BigDecimal minAmount, BigDecimal maxAmount) {

        List<Predicate> predicates = new ArrayList<>();

        if (type != null && !type.trim().isEmpty()) {
            predicates.add(cb.equal(transaction.get("type"), type.trim()));
        }

        if (status != null && !status.trim().isEmpty()) {
            predicates.add(cb.equal(transaction.get("status"), status.trim()));
        }

        if (agentId != null) {
            predicates.add(cb.equal(transaction.get("idAgentImplique"), agentId));
        }

        if (startDate != null) {
            predicates.add(cb.greaterThanOrEqualTo(transaction.get("date"), startDate));
        }

        if (endDate != null) {
            predicates.add(cb.lessThanOrEqualTo(transaction.get("date"), endDate));
        }

        if (minAmount != null) {
            predicates.add(cb.greaterThanOrEqualTo(transaction.get("montant"), minAmount));
        }

        if (maxAmount != null) {
            predicates.add(cb.lessThanOrEqualTo(transaction.get("montant"), maxAmount));
        }

        return predicates;
    }
}