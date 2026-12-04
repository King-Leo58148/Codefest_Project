import { useState } from 'react'
import { RETURN_TYPES, validateTerms, termsPayload } from './terms'

const input = 'w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-slate-900 focus:ring-2 focus:ring-slate-200'

/** Bid or counter-offer form. `onSubmit` receives the API payload and may throw. */
function TermsForm({ initial, submitLabel, busyLabel, onSubmit, onCancel }) {
  const [form, setForm] = useState({
    amount: initial?.amount ?? '',
    returnType: initial?.returnType ?? 'REVENUE_SHARE',
    returnValue: initial?.returnValue ?? '',
    timelineMonths: initial?.timelineMonths ?? '',
    note: '',
  })
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const update = (field) => (e) => setForm((prev) => ({ ...prev, [field]: e.target.value }))

  const submit = async (e) => {
    e.preventDefault()
    const problem = validateTerms(form)
    if (problem) {
      setError(problem)
      return
    }
    setError('')
    setBusy(true)
    try {
      await onSubmit(termsPayload(form))
    } catch (err) {
      setError(err.message || 'Something went wrong.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit} className="space-y-3">
      {error && <div className="bg-red-50 text-red-700 border border-red-200 p-3 rounded-xl text-sm">{error}</div>}
      <label className="block text-xs font-medium text-slate-600">Amount (GH₵)
        <input type="number" min="1" step="0.01" required className={input} value={form.amount} onChange={update('amount')} />
      </label>
      <label className="block text-xs font-medium text-slate-600">Return type
        <select className={input} value={form.returnType} onChange={update('returnType')}>
          {RETURN_TYPES.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </select>
      </label>
      <label className="block text-xs font-medium text-slate-600">
        {form.returnType === 'FIXED' ? 'Return (GH₵)' : 'Return (%)'}
        <input type="number" min="0" step="0.01" required className={input} value={form.returnValue} onChange={update('returnValue')} />
      </label>
      {form.returnType !== 'EQUITY' && (
        <label className="block text-xs font-medium text-slate-600">Timeline (months, 1-120)
          <input type="number" min="1" max="120" step="1" required className={input} value={form.timelineMonths} onChange={update('timelineMonths')} />
        </label>
      )}
      <label className="block text-xs font-medium text-slate-600">Note (optional)
        <textarea rows={2} className={input} value={form.note} onChange={update('note')} />
      </label>
      <div className="flex gap-2">
        <button type="submit" disabled={busy} className="cta-button flex-1">{busy ? busyLabel : submitLabel}</button>
        {onCancel && <button type="button" onClick={onCancel} className="pill-button">Cancel</button>}
      </div>
    </form>
  )
}

export default TermsForm
