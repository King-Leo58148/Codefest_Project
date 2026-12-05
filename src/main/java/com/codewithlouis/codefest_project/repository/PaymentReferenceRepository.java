package com.codewithlouis.codefest_project.repository;

import com.codewithlouis.codefest_project.model.PaymentReference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentReferenceRepository extends JpaRepository<PaymentReference, Integer> {
    Optional<PaymentReference> findByReference(String reference);
    List<PaymentReference> findByDealIdAndRepaymentIdIsNullOrderByIdDesc(Integer dealId);
    List<PaymentReference> findByRepaymentIdOrderByIdDesc(Integer repaymentId);
}
