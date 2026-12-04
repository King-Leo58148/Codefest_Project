package com.codewithlouis.codefest_project.repository;


import com.codewithlouis.codefest_project.model.Repayment;
import com.codewithlouis.codefest_project.model.RepaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface RepaymentRepository extends JpaRepository<Repayment, Integer> {

    java.util.Optional<Repayment> findByTransferReference(String transferReference);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Repayment r WHERE r.id = :id")
    Optional<Repayment> findByIdForUpdate(@Param("id") Integer id);

    List<Repayment> findByDealId(Integer dealId);
    List<Repayment> findByDealIdIn(List<Integer> dealIds);
    List<Repayment> findByStatusAndDueDateLessThanEqual(RepaymentStatus status, LocalDate date);
    List<Repayment> findByStatus(RepaymentStatus status);
    Optional<Repayment> findByPaystackRef(String paystackRef);

    /**
     * Records a newly issued checkout on an instalment that has not been collected, touching
     * no other column. Returns 0 if it was collected meanwhile.
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Repayment r SET r.paystackRef = :reference WHERE r.id = :id "
            + "AND r.status <> com.codewithlouis.codefest_project.model.RepaymentStatus.COLLECTED")
    int recordCheckoutWhileUncollected(@Param("id") Integer id, @Param("reference") String reference);
}
