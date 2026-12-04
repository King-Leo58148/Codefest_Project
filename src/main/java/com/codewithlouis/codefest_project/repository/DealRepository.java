package com.codewithlouis.codefest_project.repository;

import com.codewithlouis.codefest_project.model.Deal;
import com.codewithlouis.codefest_project.model.DealStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface DealRepository extends JpaRepository<Deal, Integer> {

    java.util.Optional<Deal> findByTransferReference(String transferReference);
    List<Deal> findByOwnerEmail(String email);
    List<Deal> findByInvestorEmail(String email);
    Optional<Deal> findByBidId(Integer bidId);
    List<Deal> findByStatus(DealStatus status);
    boolean existsByPitchIdAndStatusNot(Integer pitchId, DealStatus status);
    Optional<Deal> findByPaystackRef(String paystackRef);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM Deal d WHERE d.id = :id")
    Optional<Deal> findByIdForUpdate(@Param("id") Integer id);

    /**
     * Records a newly issued checkout on a deal that is still awaiting payment, touching no
     * other column. Returns 0 if the deal has moved on (for example it was paid meanwhile).
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Deal d SET d.paystackRef = :reference, d.platformFee = :platformFee, "
            + "d.netDisbursementAmount = :netDisbursementAmount "
            + "WHERE d.id = :id AND d.status = com.codewithlouis.codefest_project.model.DealStatus.PAYMENT_PENDING")
    int recordCheckoutWhileAwaitingPayment(@Param("id") Integer id, @Param("reference") String reference,
                                           @Param("platformFee") Double platformFee,
                                           @Param("netDisbursementAmount") Double netDisbursementAmount);
}