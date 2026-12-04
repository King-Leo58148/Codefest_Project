import api from '../api'

/**
 * Starts a Paystack checkout in a new tab and returns its reference.
 * The tab is opened before the request so pop-up blockers allow it.
 */
export async function openCheckout(path) {
  const tab = window.open('', '_blank')
  try {
    const { data } = await api.post(path)
    if (!data?.authorization_url) throw new Error('Paystack did not return a checkout link.')
    if (tab) tab.location.href = data.authorization_url
    else window.location.href = data.authorization_url
    return data.reference
  } catch (err) {
    tab?.close()
    throw err
  }
}
