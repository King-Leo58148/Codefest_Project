export const RETURN_TYPES = [
  ['EQUITY', 'Equity'],
  ['REVENUE_SHARE', 'Revenue share'],
  ['FIXED', 'Fixed return'],
]

export function describeTerms(bid) {
  if (!bid) return ''
  const value = bid.returnValue
  const months = bid.timelineMonths ? ` over ${bid.timelineMonths} months` : ''
  switch (bid.returnType) {
    case 'EQUITY': return `${value}% equity`
    case 'REVENUE_SHARE': return `${value}% of monthly revenue${months}`
    case 'FIXED': return `GH₵ ${Number(value).toLocaleString()} return${months}`
    default: return ''
  }
}

/** Mirrors the backend's bid rules so most mistakes are caught before the request. */
export function validateTerms({ amount, returnType, returnValue, timelineMonths }) {
  if (!(Number(amount) > 0)) return 'Amount must be more than zero.'
  if (!(Number(returnValue) > 0)) return 'Return must be more than zero.'
  if (returnType !== 'FIXED' && Number(returnValue) > 100) return 'A percentage cannot be more than 100.'
  if (returnType !== 'EQUITY') {
    const months = Number(timelineMonths)
    if (!Number.isInteger(months) || months < 1 || months > 120) return 'Timeline must be between 1 and 120 months.'
  }
  return ''
}

export function termsPayload(form) {
  return {
    amount: Number(form.amount),
    returnType: form.returnType,
    returnValue: Number(form.returnValue),
    timelineMonths: form.returnType === 'EQUITY' || form.timelineMonths === '' ? null : Number(form.timelineMonths),
    note: form.note?.trim() || null,
  }
}

/** Whether it is this user's move on an open bid. Older bids have no lastOfferById: they count as the investor's offer. */
export function awaitingMe(bid, me) {
  if (!me || !bid || !['PENDING', 'COUNTERED'].includes(bid.status)) return false
  const lastBy = bid.lastOfferById ?? bid.investor?.id
  return lastBy !== me.id
}
