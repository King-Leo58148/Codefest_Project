type RequestFn = (path: string, options?: RequestInit) => Promise<unknown>;

export interface PaystackInitResponse {
  authorization_url: string;
  access_code: string;
  reference: string;
}

const post = (body?: unknown): RequestInit => ({
  method: 'POST',
  ...(body === undefined ? {} : { body: JSON.stringify(body) }),
});

/** Paystack checkouts for an investment and for repayment instalments. */
export function createPaymentApi(request: RequestFn) {
  return {
    initiatePayment(dealId: string) {
      return request(`/api/deals/${dealId}/pay`, post()) as Promise<PaystackInitResponse>;
    },
    verifyPayment(dealId: string, reference?: string) {
      return request(`/api/deals/${dealId}/verify-payment`, post(reference ? { reference } : undefined));
    },
    /** The named instalment, or the oldest unpaid one when none is named. */
    initiateRepayment(dealId: string, repaymentId?: string) {
      const path = repaymentId
        ? `/api/deals/${dealId}/repayments/${repaymentId}/pay`
        : `/api/deals/${dealId}/repay`;
      return request(path, post()) as Promise<PaystackInitResponse>;
    },
    verifyRepayment(dealId: string, repaymentId: string, reference?: string) {
      return request(
        `/api/deals/${dealId}/repayments/${repaymentId}/verify-payment`,
        post(reference ? { reference } : undefined)
      );
    },
  };
}
