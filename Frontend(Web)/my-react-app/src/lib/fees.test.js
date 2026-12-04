import { test } from 'node:test'
import assert from 'node:assert/strict'
import { checkoutCharge } from './fees.js'

// Mirrors PaystackService.initializePayment: fee = min(1% of amount, GH₵ 100), charged on top.
test('a GH₵ 1,000 deal charges GH₵ 1,010 (1% fee on top)', () => {
  assert.deepEqual(checkoutCharge(1000), { amount: 1000, fee: 10, total: 1010 })
})

test('the fee is capped at GH₵ 100', () => {
  assert.deepEqual(checkoutCharge(50000), { amount: 50000, fee: 100, total: 50100 })
  assert.deepEqual(checkoutCharge(10000), { amount: 10000, fee: 100, total: 10100 })
})

test('the total is rounded to pesewas the way the server rounds it, and the parts add up', () => {
  // server: Math.round((1234.56 + 12.3456) * 100) = Math.round(124690.56) = 124691 pesewas
  const charge = checkoutCharge(1234.56)
  assert.equal(charge.total, 1246.91)
  assert.equal(charge.fee, 12.35)
  assert.equal(Math.round((charge.amount + charge.fee) * 100), Math.round(charge.total * 100))
})

test('a missing amount charges nothing', () => {
  assert.deepEqual(checkoutCharge(undefined), { amount: 0, fee: 0, total: 0 })
})
