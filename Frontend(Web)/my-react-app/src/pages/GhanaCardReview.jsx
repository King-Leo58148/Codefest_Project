import { useState, useEffect } from 'react'
import { RefreshCw, ExternalLink } from 'lucide-react'
import api from '../api'
import { errorMessage } from '../lib/session'

function GhanaCardReview() {
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busyId, setBusyId] = useState(null)

  async function load() {
    setLoading(true)
    setError('')
    try {
      const res = await api.get('/api/admin/verifications/ghana-card/pending')
      setItems(Array.isArray(res.data) ? res.data : [])
    } catch (err) {
      setError(errorMessage(err, 'Failed to load pending Ghana Cards.'))
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { load() }, [])

  const decide = async (item, decision) => {
    if (decision === 'reject' && !window.confirm(`Reject ${item.name}'s Ghana Card? They will have to submit it again.`)) return
    setBusyId(item.userId)
    setError('')
    setNotice('')
    try {
      await api.put(`/api/admin/verifications/ghana-card/${item.userId}/${decision}`)
      setItems((prev) => prev.filter((i) => i.userId !== item.userId))
      setNotice(`${item.name}'s card was ${decision === 'approve' ? 'approved' : 'rejected'}.`)
    } catch (err) {
      setError(errorMessage(err, `Could not ${decision} this card.`))
    } finally {
      setBusyId(null)
    }
  }

  return (
    <div className="space-y-6 pb-12">
      <div className="flex items-center justify-between gap-4">
        <div>
          <h2 className="text-2xl font-semibold text-slate-900">Ghana Card Review</h2>
          <p className="text-slate-500 text-sm mt-1">Check that the photo matches the card number and the name on the account.</p>
        </div>
        <button onClick={load} className="pill-button inline-flex items-center gap-2"><RefreshCw size={14} /> Refresh</button>
      </div>

      {error && <div className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700">{error}</div>}
      {notice && <div className="rounded-xl border border-green-200 bg-green-50 p-4 text-sm text-green-800">{notice}</div>}

      {loading ? (
        <p className="p-10 text-center text-slate-500 text-sm">Loading...</p>
      ) : items.length === 0 ? (
        <div className="bg-white rounded-3xl border border-slate-200 p-12 text-center text-slate-500 text-sm">No cards are waiting for review.</div>
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {items.map((item) => (
            <div key={item.userId} className="bg-white rounded-2xl border border-slate-200 p-5 shadow-sm space-y-3">
              <div>
                <p className="font-semibold text-slate-900">{item.name}</p>
                <p className="text-xs text-slate-500">{item.email}</p>
                <p className="text-sm text-slate-700 mt-1 font-mono">{item.cardNumber}</p>
              </div>
              {item.imageUrl ? (
                <a href={item.imageUrl} target="_blank" rel="noreferrer" className="block">
                  <img src={item.imageUrl} alt={`Ghana Card submitted by ${item.name}`} className="w-full max-h-56 object-contain rounded-lg border border-slate-200 bg-slate-50" />
                  <span className="mt-1 inline-flex items-center gap-1 text-xs text-slate-500"><ExternalLink size={12} /> Open full size</span>
                </a>
              ) : (
                <p className="text-xs text-rose-700">No image was uploaded.</p>
              )}
              <div className="flex gap-2">
                <button onClick={() => decide(item, 'approve')} disabled={busyId === item.userId}
                  className="flex-1 rounded-lg bg-emerald-600 px-3 py-2 text-xs font-semibold text-white hover:bg-emerald-700 disabled:opacity-50">
                  Approve
                </button>
                <button onClick={() => decide(item, 'reject')} disabled={busyId === item.userId}
                  className="flex-1 rounded-lg border border-rose-200 px-3 py-2 text-xs font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50">
                  Reject
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}

export default GhanaCardReview
