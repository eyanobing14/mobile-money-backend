package com.mobilemoney.walletservice.specification;

import com.mobilemoney.walletservice.entity.Transaction;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class TransactionSpecifications {

    public static Specification<Transaction> hasUserId(Long userId) {
        return (root, query, criteriaBuilder) ->
                criteriaBuilder.or(
                        criteriaBuilder.equal(root.get("idSender"), userId),
                        criteriaBuilder.equal(root.get("idReceiver"), userId)
                );
    }

    public static Specification<Transaction> hasType(String type) {
        return (root, query, criteriaBuilder) ->
                type == null ? null : criteriaBuilder.equal(root.get("type"), type);
    }

    public static Specification<Transaction> hasStatus(String status) {
        return (root, query, criteriaBuilder) ->
                status == null ? null : criteriaBuilder.equal(root.get("status"), status);
    }

    public static Specification<Transaction> dateBetween(LocalDateTime startDate, LocalDateTime endDate) {
        return (root, query, criteriaBuilder) -> {
            if (startDate == null && endDate == null) return null;
            if (startDate == null) return criteriaBuilder.lessThanOrEqualTo(root.get("date"), endDate);
            if (endDate == null) return criteriaBuilder.greaterThanOrEqualTo(root.get("date"), startDate);
            return criteriaBuilder.between(root.get("date"), startDate, endDate);
        };
    }

    public static Specification<Transaction> amountBetween(BigDecimal minAmount, BigDecimal maxAmount) {
        return (root, query, criteriaBuilder) -> {
            if (minAmount == null && maxAmount == null) return null;
            if (minAmount == null) return criteriaBuilder.lessThanOrEqualTo(root.get("montant"), maxAmount);
            if (maxAmount == null) return criteriaBuilder.greaterThanOrEqualTo(root.get("montant"), minAmount);
            return criteriaBuilder.between(root.get("montant"), minAmount, maxAmount);
        };
    }
}