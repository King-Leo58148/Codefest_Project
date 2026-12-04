import { useState } from 'react'
import api from '../../api'
import { errorMessage } from '../../lib/session'
import TermsForm from './TermsForm'
import { awaitingMe } from './terms'

/** Accept, reject or counter an open bid. `onChange(updatedBid)` runs after each action. */
const OPEN = ['PENDING', 'COUNTERED']

function BidActions({ bid, me, onChange }) {
  const [busy, setBusy] = useState('')
  const [error, setError] = useState('')
  const [countering, setCountering] = useState(false)
  const open = OPEN.includes(bid.status)
  if (!open) return null

  const act = async (action) => {
    setBusy(action)
    setError('')
    try {
      const res = await api.put(`/api/bids/${bid.id}/${action}`)
      onChange?.(res.data)
    } catch (err) {
      setError(errorMessage(err, `Could not ${action} this bid.`))
    } finally {
      setBusy('')
    }
  }

  const counter = async (payload) => {
    try {
      const res = await api.put(`/api/bids/${bid.id}/counter`, payload)
      setCountering(false)
      onChange?.(res.data)
    } catch (err) {
      throw new Error(errorMessage(err, 'Could not send the counter-offer.'), { cause: err })
    }
  }

  const myTurn = awaitingMe(bid, me)

  return (
    <div className="mt-3 space-y-2">
      {error && <div className="bg-red-50 text-red-700 border border-red-200 p-2 rounded-lg text-xs">{error}</div>}
      {countering ? (
        <TermsForm initial={bid} submitLabel="Send counter-offer" busyLabel="Sending..."
          onSubmit={counter} onCancel={() => setCountering(false)} />
      ) : (
        <div className="flex flex-wrap gap-2">
          {myTurn ? (
            <button disabled={!!busy} onClick={() => act('accept')}
              className="rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-emerald-700 disabled:opacity-50">
              {busy === 'accept' ? 'Accepting...' : 'Accept'}
            </button>
          ) : (
            <span className="text-xs text-slate-500 self-center">Waiting for the other side to respond.</span>
          )}
          <button disabled={!!busy} onClick={() => setCountering(true)}
            className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50">
            Counter
          </button>
          <button disabled={!!busy} onClick={() => act('reject')}
            className="rounded-lg border border-red-200 px-3 py-1.5 text-xs font-semibold text-red-600 hover:bg-red-50 disabled:opacity-50">
            {busy === 'reject' ? 'Rejecting...' : 'Reject'}
          </button>
        </div>
      )}
    </div>
  )
}

export default BidActions
