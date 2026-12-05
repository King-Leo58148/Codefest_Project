import assert from 'node:assert/strict';
import test from 'node:test';

import { createPaymentApi } from './paymentApi';

function recorder() {
  const calls: { path: string; options?: RequestInit }[] = [];
  const api = createPaymentApi(async (path, options) => {
    calls.push({ path, options });
    return { reference: 'ref', authorization_url: 'https://pay.test', access_code: 'x' };
  });
  return { api, calls };
}

test('verifies an investment against its deal', async () => {
  const { api, calls } = recorder();
  await api.verifyPayment('12', 'ref-1');
  assert.equal(calls[0].path, '/api/deals/12/verify-payment');
  assert.equal(calls[0].options?.method, 'POST');
  assert.deepEqual(JSON.parse(String(calls[0].options?.body)), { reference: 'ref-1' });
});

test('verifies a repayment against its deal and instalment', async () => {
  const { api, calls } = recorder();
  await api.verifyRepayment('12', '7', 'ref-2');
  assert.equal(calls[0].path, '/api/deals/12/repayments/7/verify-payment');
  assert.deepEqual(JSON.parse(String(calls[0].options?.body)), { reference: 'ref-2' });
});

test('pays a named instalment of the deal, never a custom amount', async () => {
  const { api, calls } = recorder();
  await api.initiateRepayment('12', '7');
  await api.initiateRepayment('12');
  assert.deepEqual(calls.map((c) => c.path), ['/api/deals/12/repayments/7/pay', '/api/deals/12/repay']);
  assert.equal(calls[1].options?.body, undefined);
});
