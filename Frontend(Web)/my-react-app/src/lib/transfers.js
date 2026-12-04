const STALE_MS = 15 * 60 * 1000

/** Mirrors the backend: a payout can be retried when it failed, never started, or has been pending for 15 minutes. */
export function canRetryTransfer(item, now = Date.now()) {
  const status = item.transferStatus || 'NOT_STARTED'
  if (status === 'FAILED' || status === 'NOT_STARTED') return true
  if (status === 'PENDING' && item.transferAttemptedAt) {
    return now - new Date(item.transferAttemptedAt).getTime() > STALE_MS
  }
  return false
}
