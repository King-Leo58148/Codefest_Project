package com.codewithlouis.codefest_project.request;

import com.codewithlouis.codefest_project.model.ReturnType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class BidRequest {
    @NotNull(message = "Amount is required")
    @Positive(message = "Amount must be greater than zero")
    private Double amount;

    @NotNull(message = "Return type is required")
    private ReturnType returnType;

    @NotNull(message = "Return value is required")
    @Positive(message = "Return value must be greater than zero")
    private Double returnValue;

    private Integer timelineMonths;

    private String note;

    @AssertTrue(message = "A timeline of 1 to 120 months is required")
    public boolean isTimelineValid() {
        if (timelineMonths == null) {
            return returnType == ReturnType.EQUITY;
        }
        return timelineMonths >= 1 && timelineMonths <= 120;
    }

    @AssertTrue(message = "A percentage return cannot exceed 100")
    public boolean isPercentageValid() {
        return returnType == ReturnType.FIXED || returnValue == null || returnValue <= 100;
    }
}
