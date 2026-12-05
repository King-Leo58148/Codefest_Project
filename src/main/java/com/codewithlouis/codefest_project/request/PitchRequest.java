package com.codewithlouis.codefest_project.request;


import com.codewithlouis.codefest_project.model.OfferType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;
import java.time.LocalDate;

@Data
public class PitchRequest {

    @NotBlank
    private String businessName;

    @NotBlank
    private String description;

    @NotNull
    @PositiveOrZero
    private Double monthlyIncome;

    @NotNull
    @Positive
    private Double amountNeeded;

    @NotNull
    private String offerType;

    @PositiveOrZero
    private Double offerValue;

    private String location;

    @NotBlank
    private String industry;

    private String shortDescription;
    private String imageUrl;
    private Double amountRaised;
    @PositiveOrZero
    private Double minimumInvestment;
    private Double preMoneyValuation;
    private Integer foundedYear;
    private Double revenue;
    private LocalDate campaignEndDate;
}