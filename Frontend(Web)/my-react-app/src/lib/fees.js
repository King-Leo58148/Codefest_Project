/** Same rule as PaystackService.calculatePlatformFee: 1% of the amount, at most GH₵ 100. */
export const FEE_RATE = 0.01
export const FEE_CAP = 100

const toPesewas = (cedis) => Math.round(cedis * 100)

/**
 * What Paystack charges the investor for a deal of `amount` cedis, computed the way
 * PaystackService.initializePayment does: round(amount + fee) to pesewas. The fee shown is
 * the charged total minus the amount, so the two lines always add up to the total.
 */
export function checkoutCharge(amount) {
  const value = Number(amount) || 0
  const fee = Math.min(value * FEE_RATE, FEE_CAP)
  const totalPesewas = toPesewas(value + fee)
  return {
    amount: value,
    fee: (totalPesewas - toPesewas(value)) / 100,
    total: totalPesewas / 100,
  }
}
