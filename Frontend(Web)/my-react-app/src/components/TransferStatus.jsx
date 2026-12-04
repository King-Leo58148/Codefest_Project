import { useState } from 'react'
import api from '../api'
import { errorMessage } from '../lib/session'
import { canRetryTransfer } from '../lib/transfers'

const STYLE = {
  SUCCESS: 'bg-emerald-50 text-emerald-800 border-emerald-200',
  PENDING: 'bg-amber-50 text-amber-800 border-amber-200',
  FAILED: 'bg-rose-50 text-rose-800 border-rose-200',
  NOT_STARTED: 'bg-slate-50 text-slate-600 border-slate-200',
}

/**
 * Payout status badge with a retry button.
 * `kind` is 'deals' or 'repayments'; `onRetried(updated)` receives the server's response.
 */
function TransferStatus({ kind, item, onRetried }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const status = item.transferStatus || 'NOT_STARTED'

  const retry = async () => {
    setBusy(true)
    setError('')
    try {
      const res = await api.post(`/api/admin/${kind}/${item.id}/retry-transfer`)
      onRetried?.(res.data)
    } catch (err) {
      setError(errorMessage(err, 'Retry failed.'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="flex flex-col items-start gap-1">
      <span className={`inline-flex text-[11px] font-semibold px-2 py-0.5 rounded-md border ${STYLE[status] || STYLE.NOT_STARTED}`}>
        Payout: {status.replace('_', ' ')}
      </span>
      {canRetryTransfer(item) && (
        <button onClick={retry} disabled={busy}
          className="text-xs font-semibold text-slate-700 underline hover:text-slate-900 disabled:opacity-50">
          {busy ? 'Retrying...' : 'Retry payout'}
        </button>
      )}
      {error && <span className="text-xs text-rose-700">{error}</span>}
    </div>
  )
}

export default TransferStatus
