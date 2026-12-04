import { test } from 'node:test'
import assert from 'node:assert/strict'
import { validateTerms, termsPayload, awaitingMe, describeTerms } from './terms.js'

const ok = { amount: '500', returnType: 'REVENUE_SHARE', returnValue: '10', timelineMonths: '6' }

test('valid terms pass', () => {
  assert.equal(validateTerms(ok), '')
})

test('amount and return must be above zero', () => {
  assert.match(validateTerms({ ...ok, amount: '0' }), /Amount/)
  assert.match(validateTerms({ ...ok, returnValue: '' }), /Return/)
})

test('percentages are capped at 100 but fixed returns are not', () => {
  assert.match(validateTerms({ ...ok, returnValue: '101' }), /100/)
  assert.match(validateTerms({ ...ok, returnType: 'EQUITY', returnValue: '101' }), /100/)
  assert.equal(validateTerms({ ...ok, returnType: 'FIXED', returnValue: '5000' }), '')
})

test('non-equity terms need a whole timeline from 1 to 120 months', () => {
  for (const months of ['', '0', '121', '2.5']) {
    assert.match(validateTerms({ ...ok, timelineMonths: months }), /Timeline/, `months=${months}`)
  }
  assert.equal(validateTerms({ ...ok, timelineMonths: '120' }), '')
  assert.equal(validateTerms({ ...ok, returnType: 'EQUITY', timelineMonths: '' }), '')
})

test('equity payloads drop the timeline and numbers are sent as numbers', () => {
  assert.deepEqual(termsPayload({ ...ok, returnType: 'EQUITY', note: '  ' }),
    { amount: 500, returnType: 'EQUITY', returnValue: 10, timelineMonths: null, note: null })
  assert.equal(termsPayload(ok).timelineMonths, 6)
})

test('only the side that did not make the last offer may accept it', () => {
  const owner = { id: 1 }
  const investor = { id: 2 }
  const bid = { status: 'PENDING', investor, lastOfferById: 2 }
  assert.equal(awaitingMe(bid, owner), true)
  assert.equal(awaitingMe(bid, investor), false)
  const countered = { ...bid, status: 'COUNTERED', lastOfferById: 1 }
  assert.equal(awaitingMe(countered, owner), false)
  assert.equal(awaitingMe(countered, investor), true)
})

test('an older bid without lastOfferById counts as the investor offer', () => {
  const bid = { status: 'COUNTERED', investor: { id: 2 }, lastOfferById: null }
  assert.equal(awaitingMe(bid, { id: 1 }), true)
  assert.equal(awaitingMe(bid, { id: 2 }), false)
})

test('decided bids await nobody', () => {
  for (const status of ['ACCEPTED', 'REJECTED']) {
    assert.equal(awaitingMe({ status, investor: { id: 2 }, lastOfferById: 2 }, { id: 1 }), false)
  }
})

test('terms are described per return type', () => {
  assert.equal(describeTerms({ returnType: 'EQUITY', returnValue: 10 }), '10% equity')
  assert.equal(describeTerms({ returnType: 'REVENUE_SHARE', returnValue: 5, timelineMonths: 12 }), '5% of monthly revenue over 12 months')
})
