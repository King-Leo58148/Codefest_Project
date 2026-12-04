import api from '../api'

const KEY = 'pendingPayments'

function load() {
  try {
    return JSON.parse(localStorage.getItem(KEY)) || {}
  } catch {
    return {}
  }
}

/** Remembers the Paystack reference for a deal or instalment so "I've paid" can verify it after a reload. */
export function rememberReference(slot, reference) {
  const all = load()
  all[slot] = reference
  localStorage.setItem(KEY, JSON.stringify(all))
}

export function rememberedReference(slot) {
  return load()[slot] || null
}

export function forgetReference(slot) {
  const all = load()
  delete all[slot]
  localStorage.setItem(KEY, JSON.stringify(all))
}

/**
 * Starts a Paystack checkout in a new tab and returns its reference.
 * The tab is opened before the request so pop-up blockers allow it.
 */
export async function openCheckout(path, slot) {
  const tab = window.open('', '_blank')
  try {
    const { data } = await api.post(path)
    if (!data?.authorization_url) throw new Error('Paystack did not return a checkout link.')
    rememberReference(slot, data.reference)
    if (tab) tab.location.href = data.authorization_url
    else window.location.href = data.authorization_url
    return data.reference
  } catch (err) {
    tab?.close()
    throw err
  }
}
