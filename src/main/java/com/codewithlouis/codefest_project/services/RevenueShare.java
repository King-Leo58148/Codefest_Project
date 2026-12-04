package com.codewithlouis.codefest_project.services;

import com.codewithlouis.codefest_project.exceptions.BusinessRuleException;
import com.codewithlouis.codefest_project.model.ReturnType;

/**
 * A revenue share is a percentage of the monthly income the business declared. The one rule
 * about when such terms are usable, shared by bidding and by payment so the two cannot drift.
 */
public final class RevenueShare {

    private RevenueShare() {
    }

    /** One month's share in pesewas: income (GHS) x percent / 100 x 100. */
    public static long monthlyPesewas(double monthlyIncome, double percent) {
        return Math.round(monthlyIncome * percent);
    }

    /** Refuses revenue-share terms that would repay nothing, such as a share of zero income. */
    public static void requireRepaysSomething(ReturnType returnType, Double percent, Double monthlyIncome) {
        if (returnType != ReturnType.REVENUE_SHARE) {
            return;
        }
        if (monthlyIncome == null || monthlyIncome <= 0 || percent == null
                || monthlyPesewas(monthlyIncome, percent) < 1) {
            throw new BusinessRuleException("A revenue share needs a business with monthly income above zero, "
                    + "otherwise it would repay nothing. Please offer fixed or equity terms instead.");
        }
    }
}
