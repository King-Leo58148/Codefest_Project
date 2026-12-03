package com.codewithlouis.codefest_project.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Every Paystack charge this application asked for, and what it must amount to. */
@Entity
@Data
@NoArgsConstructor
@Table(name = "payment_references")
public class PaymentReference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true)
    private String reference;

    @Column(nullable = false)
    private Integer dealId;

    /** null for the investment itself */
    private Integer repaymentId;

    @Column(nullable = false)
    private long amountPesewas;

    private LocalDateTime createdAt = LocalDateTime.now();

    public PaymentReference(String reference, Integer dealId, Integer repaymentId, long amountPesewas) {
        this.reference = reference;
        this.dealId = dealId;
        this.repaymentId = repaymentId;
        this.amountPesewas = amountPesewas;
    }
}
