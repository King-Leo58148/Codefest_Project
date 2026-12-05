import { useState, useEffect } from 'react'
import { useSearchParams } from 'react-router-dom'
import { RefreshCw, Search } from 'lucide-react'
import api from '../api'
import { errorMessage } from '../lib/session'
import TransferStatus from '../components/TransferStatus'
import { needsPayoutAttention } from '../lib/transfers'

const TABS = [
  ['ALL', 'All'],
  ['PENDING', 'Due'],
  ['MISSED', 'Missed'],
  ['COLLECTED', 'Collected'],
  ['PAYOUT_ISSUE', 'Payout needs attention'],
]

const STATUS_STYLE = {
  PENDING: 'bg-amber-50 text-amber-900 border-amber-200',
  MISSED: 'bg-rose-50 text-rose-900 border-rose-200',
  COLLECTED: 'bg-emerald-50 text-emerald-800 border-emerald-200',
}

function RepaymentTracking() {
  const [searchParams] = useSearchParams()
  const [repayments, setRepayments] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [tab, setTab] = useState('ALL')
  const [query, setQuery] = useState(searchParams.get('search') || '')

  async function load() {
    setLoading(true)
    setError('')
    try {
      const res = await api.get('/api/admin/repayments')
      setRepayments(Array.isArray(res.data) ? res.data : [])
    } catch (err) {
      setError(errorMessage(err, 'Failed to load repayments.'))
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { load() }, [])

  const replace = (updated) => setRepayments((prev) => prev.map((r) => (r.id === updated.id ? { ...r, ...updated } : r)))

  const payoutIssue = needsPayoutAttention
  const q = query.trim().toLowerCase()
  const shown = repayments
    .filter((r) => (tab === 'ALL' ? true : tab === 'PAYOUT_ISSUE' ? payoutIssue(r) : r.status === tab))
    .filter((r) => {
      if (!q) return true
      const d = r.deal || {}
      return [d.pitch?.businessName, d.owner?.name, d.investor?.name, r.paystackRef]
        .some((v) => (v || '').toLowerCase().includes(q))
    })
    .sort((a, b) => String(a.dueDate).localeCompare(String(b.dueDate)))

  const count = (key) => repayments.filter((r) => (key === 'PAYOUT_ISSUE' ? payoutIssue(r) : key === 'ALL' || r.status === key)).length

  return (
    <div className="space-y-6 pb-12">
      <div className="flex items-center justify-between gap-4">
        <div>
          <h2 className="text-2xl font-semibold text-slate-900">Repayment Tracking</h2>
          <p className="text-slate-500 text-sm mt-1">Every instalment owed by businesses, and the payout to each investor.</p>
        </div>
        <button onClick={load} className="pill-button inline-flex items-center gap-2"><RefreshCw size={14} /> Refresh</button>
      </div>

      <div className="flex flex-wrap gap-2">
        {TABS.map(([key, label]) => (
          <button key={key} onClick={() => setTab(key)}
            className={`rounded-full px-3 py-1.5 text-xs font-semibold border ${tab === key ? 'bg-slate-900 text-white border-slate-900' : 'bg-white text-slate-600 border-slate-200'}`}>
            {label} ({count(key)})
          </button>
        ))}
      </div>

      <div className="relative max-w-sm">
        <Search size={14} className="absolute left-3 top-3 text-slate-400" />
        <input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Business, owner, investor or reference"
          className="w-full rounded-xl border border-slate-200 pl-9 pr-3 py-2 text-sm outline-none focus:border-slate-900" />
      </div>

      {error && <div className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700">{error}</div>}

      <div className="bg-white rounded-3xl border border-slate-200 overflow-x-auto shadow-sm">
        {loading ? (
          <p className="p-10 text-center text-slate-500 text-sm">Loading repayments...</p>
        ) : shown.length === 0 ? (
          <p className="p-10 text-center text-slate-500 text-sm">No repayments match.</p>
        ) : (
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50 border-b border-slate-200 text-slate-600">
              <tr>
                <th className="px-5 py-3">Business</th>
                <th className="px-5 py-3">#</th>
                <th className="px-5 py-3">Due</th>
                <th className="px-5 py-3">Amount</th>
                <th className="px-5 py-3">Status</th>
                <th className="px-5 py-3">Investor payout</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {shown.map((r) => (
                <tr key={r.id}>
                  <td className="px-5 py-3">
                    <div className="font-medium text-slate-900">{r.deal?.pitch?.businessName || `Deal ${r.deal?.id ?? ''}`}</div>
                    <div className="text-xs text-slate-500">{r.deal?.owner?.name} → {r.deal?.investor?.name}</div>
                  </td>
                  <td className="px-5 py-3">{r.installmentNumber}</td>
                  <td className="px-5 py-3">{r.dueDate}</td>
                  <td className="px-5 py-3">GH₵ {Number(r.amount).toLocaleString()}</td>
                  <td className="px-5 py-3">
                    <span className={`text-[11px] font-semibold px-2 py-0.5 rounded-md border ${STATUS_STYLE[r.status] || ''}`}>{r.status}</span>
                  </td>
                  <td className="px-5 py-3">
                    {r.status === 'COLLECTED'
                      ? <TransferStatus kind="repayments" item={r} onRetried={replace} />
                      : <span className="text-xs text-slate-400">Not collected yet</span>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  )
}

export default RepaymentTracking
