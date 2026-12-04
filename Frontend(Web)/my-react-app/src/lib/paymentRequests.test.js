import { test } from 'node:test'
import assert from 'node:assert/strict'
import { verifyPaymentRequest } from './paymentRequests.js'

// The server checks every reference it issued when none is sent (PaystackService.requirePaid),
// so sending only the latest one would miss an earlier checkout the user actually paid.
test('"I have paid" on a deal sends no reference, even after several checkouts', () => {
  assert.deepEqual(verifyPaymentRequest(7), {
    path: '/api/deals/7/verify-payment',
    body: {},
  })
})

test('"I have paid" on an instalment sends no reference either', () => {
  assert.deepEqual(verifyPaymentRequest(7, 3), {
    path: '/api/deals/7/repayments/3/verify-payment',
    body: {},
  })
})
