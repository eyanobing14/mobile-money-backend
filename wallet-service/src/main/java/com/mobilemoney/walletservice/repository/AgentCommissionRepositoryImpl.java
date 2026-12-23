package com.mobilemoney.walletservice.repository;

import com.mobilemoney.walletservice.entity.AgentCommission;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class AgentCommissionRepositoryImpl implements AgentCommissionRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<AgentCommission> findByAgentWithFilters(
            Long idAgent, LocalDateTime startDate, LocalDateTime endDate,
            Boolean paidOnly, Pageable pageable) {

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<AgentCommission> query = cb.createQuery(AgentCommission.class);
        Root<AgentCommission> commission = query.from(AgentCommission.class);

        List<Predicate> predicates = buildPredicates(cb, commission, idAgent, startDate, endDate, paidOnly);

        query.where(predicates.toArray(new Predicate[0]));
        query.orderBy(cb.desc(commission.get("dateAttribution")));

        // Query pour les résultats
        TypedQuery<AgentCommission> typedQuery = entityManager.createQuery(query);

        // Gestion de la pagination
        if (pageable.isPaged()) {
            typedQuery.setFirstResult((int) pageable.getOffset());
            typedQuery.setMaxResults(pageable.getPageSize());
        }

        List<AgentCommission> result = typedQuery.getResultList();

        // Query pour le count
        long total = countByAgentWithFilters(idAgent, startDate, endDate, paidOnly);

        return new PageImpl<>(result, pageable, total);
    }

    @Override
    public long countByAgentWithFilters(
            Long idAgent, LocalDateTime startDate, LocalDateTime endDate,
            Boolean paidOnly) {

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<AgentCommission> commission = countQuery.from(AgentCommission.class);

        List<Predicate> predicates = buildPredicates(cb, commission, idAgent, startDate, endDate, paidOnly);

        countQuery.select(cb.count(commission));
        countQuery.where(predicates.toArray(new Predicate[0]));

        return entityManager.createQuery(countQuery).getSingleResult();
    }

    @Override
    public List<AgentCommission> findByAgentWithFiltersForExport(
            Long idAgent, LocalDateTime startDate, LocalDateTime endDate,
            Boolean paidOnly) {

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<AgentCommission> query = cb.createQuery(AgentCommission.class);
        Root<AgentCommission> commission = query.from(AgentCommission.class);

        List<Predicate> predicates = buildPredicates(cb, commission, idAgent, startDate, endDate, paidOnly);

        query.where(predicates.toArray(new Predicate[0]));
        query.orderBy(cb.desc(commission.get("dateAttribution")));

        return entityManager.createQuery(query).getResultList();
    }

    private List<Predicate> buildPredicates(CriteriaBuilder cb, Root<AgentCommission> commission,
                                            Long idAgent, LocalDateTime startDate, LocalDateTime endDate,
                                            Boolean paidOnly) {

        List<Predicate> predicates = new ArrayList<>();

        predicates.add(cb.equal(commission.get("idAgent"), idAgent));

        if (startDate != null) {
            predicates.add(cb.greaterThanOrEqualTo(commission.get("dateAttribution"), startDate));
        }

        if (endDate != null) {
            predicates.add(cb.lessThanOrEqualTo(commission.get("dateAttribution"), endDate));
        }

        if (paidOnly != null) {
            if (paidOnly) {
                predicates.add(cb.equal(commission.get("status"), "paid"));
            } else {
                predicates.add(cb.notEqual(commission.get("status"), "paid"));
            }
        }

        return predicates;
    }
}