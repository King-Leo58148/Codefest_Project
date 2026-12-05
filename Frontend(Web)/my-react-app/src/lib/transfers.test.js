import { test } from 'node:test'
import assert from 'node:assert/strict'
import { canRetryTransfer, payoutStatus, needsPayoutAttention } from './transfers.js'

const now = Date.parse('2026-12-04T12:00:00Z')

test('failed or never-started payouts can be retried', () => {
  assert.equal(canRetryTransfer({ transferStatus: 'FAILED' }, now), true)
  assert.equal(canRetryTransfer({ transferStatus: 'NOT_STARTED' }, now), true)
  assert.equal(canRetryTransfer({ transferStatus: null }, now), true)
})

test('a successful payout cannot be retried', () => {
  assert.equal(canRetryTransfer({ transferStatus: 'SUCCESS' }, now), false)
})

test('a pending payout can be retried only after 15 minutes', () => {
  const at = (minutes) => new Date(now - minutes * 60000).toISOString()
  assert.equal(canRetryTransfer({ transferStatus: 'PENDING', transferAttemptedAt: at(14) }, now), false)
  assert.equal(canRetryTransfer({ transferStatus: 'PENDING', transferAttemptedAt: at(16) }, now), true)
  assert.equal(canRetryTransfer({ transferStatus: 'PENDING' }, now), false)
})

// Records paid out before payout tracking existed have no transferStatus, but the deal is
// disbursed (or the repayment has transferredAt). TransferService refuses to send them again.
test('a deal paid out before payout tracking shows as paid and cannot be retried', () => {
  const legacy = { id: 1, status: 'ACTIVE', transferStatus: null, disbursed: true }
  assert.equal(payoutStatus(legacy), 'SUCCESS')
  assert.equal(canRetryTransfer(legacy, now), false)
})

test('a repayment passed on before payout tracking shows as paid, cannot be retried, and needs no attention', () => {
  const legacy = { id: 2, status: 'COLLECTED', transferStatus: null, transferredAt: '2026-01-05T10:00:00' }
  assert.equal(payoutStatus(legacy), 'SUCCESS')
  assert.equal(canRetryTransfer(legacy, now), false)
  assert.equal(needsPayoutAttention(legacy), false)
})

test('an untracked payout that never happened still shows as not started and can be retried', () => {
  const deal = { id: 3, status: 'ACTIVE', transferStatus: null, disbursed: false }
  const repayment = { id: 4, status: 'COLLECTED', transferStatus: null, transferredAt: null }
  assert.equal(payoutStatus(deal), 'NOT_STARTED')
  assert.equal(canRetryTransfer(deal, now), true)
  assert.equal(payoutStatus(repayment), 'NOT_STARTED')
  assert.equal(canRetryTransfer(repayment, now), true)
  assert.equal(needsPayoutAttention(repayment), true)
})

test('needs attention: collected repayments whose payout failed or is pending, not uncollected or paid ones', () => {
  assert.equal(needsPayoutAttention({ status: 'COLLECTED', transferStatus: 'FAILED' }), true)
  assert.equal(needsPayoutAttention({ status: 'COLLECTED', transferStatus: 'PENDING' }), true)
  assert.equal(needsPayoutAttention({ status: 'COLLECTED', transferStatus: 'SUCCESS' }), false)
  assert.equal(needsPayoutAttention({ status: 'PENDING', transferStatus: null }), false)
})
