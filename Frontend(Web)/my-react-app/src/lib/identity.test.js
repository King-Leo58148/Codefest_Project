import { test } from 'node:test'
import assert from 'node:assert/strict'
import { isSameUser } from './identity.js'

const me = { id: 7, name: 'Ama', email: 'ama@example.com', role: 'BOTH' }

test('a pitch owner serialized with @PublicProfile (no email) is recognised by id', () => {
  const publicOwner = { id: 7, name: 'Ama', role: 'BOTH', ghanaCardVerified: true }
  assert.equal(isSameUser(publicOwner, me), true)
})

test('someone else with no email is not me', () => {
  assert.equal(isSameUser({ id: 8, name: 'Kofi' }, me), false)
})

test('a matching email alone does not make a different id me', () => {
  assert.equal(isSameUser({ id: 8, email: 'ama@example.com' }, me), false)
})

test('missing user, missing me, or missing ids are never a match', () => {
  assert.equal(isSameUser(null, me), false)
  assert.equal(isSameUser({ id: 7 }, null), false)
  assert.equal(isSameUser({ name: 'x' }, { name: 'y' }), false)
})
