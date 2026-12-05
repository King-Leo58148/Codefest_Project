/**
 * The "I have paid" request for a deal, or for one instalment when repaymentId is given.
 * It sends no reference: the server then checks every checkout it issued for that payment,
 * so an earlier checkout the user actually paid is still found.
 */
export function verifyPaymentRequest(dealId, repaymentId) {
  const path = repaymentId == null
    ? `/api/deals/${dealId}/verify-payment`
    : `/api/deals/${dealId}/repayments/${repaymentId}/verify-payment`
  return { path, body: {} }
}
