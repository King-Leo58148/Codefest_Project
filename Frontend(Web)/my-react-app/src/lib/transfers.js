const STALE_MS = 15 * 60 * 1000

/**
 * True when the money has already reached its recipient: a deal marked disbursed, or a
 * repayment with transferredAt. Records paid out before payout tracking existed have these
 * set but no transferStatus.
 */
function alreadyPaidOut(item) {
  return item.disbursed === true || !!item.transferredAt
}

/** The payout status to show for a deal or repayment. */
export function payoutStatus(item) {
  if (item.transferStatus) return item.transferStatus
  return alreadyPaidOut(item) ? 'SUCCESS' : 'NOT_STARTED'
}

/**
 * Mirrors TransferService: a payout can be retried when it has not been paid out and it failed,
 * never started, or has been pending for 15 minutes.
 */
export function canRetryTransfer(item, now = Date.now()) {
  if (alreadyPaidOut(item)) return false
  const status = payoutStatus(item)
  if (status === 'FAILED' || status === 'NOT_STARTED') return true
  if (status === 'PENDING' && item.transferAttemptedAt) {
    return now - new Date(item.transferAttemptedAt).getTime() > STALE_MS
  }
  return false
}

/** A collected repayment whose payout to the investor has not succeeded. */
export function needsPayoutAttention(repayment) {
  return repayment.status === 'COLLECTED' && payoutStatus(repayment) !== 'SUCCESS'
}
