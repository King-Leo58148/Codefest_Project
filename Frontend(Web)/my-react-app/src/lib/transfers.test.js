import { test } from 'node:test'
import assert from 'node:assert/strict'
import { canRetryTransfer } from './transfers.js'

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
