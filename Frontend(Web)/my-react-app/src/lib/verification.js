import api from '../api'

/**
 * Sends a Ghana Card for review. Resolves to 'VERIFIED', 'PENDING' (an admin will review it)
 * or 'FAILED' with the server's message.
 */
export async function submitGhanaCard(cardNumber, cardImage) {
  const form = new FormData()
  form.append('cardNumber', new Blob([cardNumber.trim().toUpperCase()], { type: 'text/plain' }))
  form.append('cardImage', cardImage)
  const { data } = await api.post('/api/verify/ghana-card', form)
  if (data?.verified) return { result: 'VERIFIED', message: data.message }
  return { result: data?.status === 'PENDING' ? 'PENDING' : 'FAILED', message: data?.message }
}

export async function verifyMomo(momoNumber) {
  const { data } = await api.post('/api/verify/momo', { momoNumber: momoNumber.replace(/\s/g, '') })
  return { verified: !!data?.verified, message: data?.message }
}
