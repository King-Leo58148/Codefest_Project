import { useState, useEffect, useCallback } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import api from '../api'
import DealChat from '../components/DealChat'
import { currentUser, errorMessage } from '../lib/session'
import { isSameUser } from '../lib/identity'
import { describeTerms } from '../components/bids/terms'
import { openCheckout } from '../lib/payments'
import { verifyPaymentRequest } from '../lib/paymentRequests'
import { checkoutCharge } from '../lib/fees'

const cedis = (n) => Number(n).toLocaleString(undefined, { maximumFractionDigits: 2 })

const STATUS_TEXT = {
  PENDING_SIGNATURES: 'Waiting for both parties to sign.',
  PENDING_MFI: 'Signed. Waiting for the partner MFI to approve.',
  MFI_APPROVED: 'Approved by the MFI.',
  PAYMENT_PENDING: 'Approved. Waiting for the investor to pay.',
  ACTIVE: 'Funded and active.',
  COMPLETED: 'Completed.',
  CANCELLED: 'Cancelled.',
}

function Party({ title, name, signed }) {
  return (
    <div className="flex items-center justify-between p-4 rounded-2xl border border-slate-200 bg-slate-50">
      <div>
        <p className="font-medium text-slate-900">{title}</p>
        <p className="text-sm text-slate-500">{name || 'N/A'}</p>
      </div>
      {signed
        ? <span className="text-green-600 bg-green-100 px-2 py-1 rounded text-xs font-bold">SIGNED</span>
        : <span className="text-slate-500 text-xs font-semibold">PENDING</span>}
    </div>
  )
}

function DealDetail() {
  const { id } = useParams()
  const navigate = useNavigate()
  const me = currentUser()
  const [deal, setDeal] = useState(null)
  const [repayments, setRepayments] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState('')

  const loadRepayments = useCallback(async () => {
    try {
      const res = await api.get(`/api/deals/${id}/repayments`)
      setRepayments(res.data || [])
    } catch {
      setRepayments([])
    }
  }, [id])

  useEffect(() => {
    let cancelled = false
    async function fetchDeal() {
      try {
        const response = await api.get(`/api/deals/${id}`)
        if (cancelled) return
        setDeal(response.data)
        if (['ACTIVE', 'COMPLETED'].includes(response.data.status)) loadRepayments()
      } catch (err) {
        if (!cancelled) setError(errorMessage(err, 'Failed to load deal details.'))
      } finally {
        if (!cancelled) setLoading(false)
      }
    }
    fetchDeal()
    return () => { cancelled = true }
  }, [id, loadRepayments])

  const run = async (label, fn) => {
    setBusy(label)
    setError('')
    setNotice('')
    try {
      await fn()
    } catch (err) {
      setError(errorMessage(err, 'Something went wrong. Please try again.'))
    } finally {
      setBusy('')
    }
  }

  const sign = () => run('sign', async () => {
    const res = await api.post(`/api/deals/${id}/sign`)
    setDeal(res.data)
    setNotice('You have signed the agreement.')
  })

  const pay = () => run('pay', async () => {
    const reference = await openCheckout(`/api/deals/${id}/pay`)
    setDeal((prev) => (prev ? { ...prev, paystackRef: reference } : prev))
    setNotice('Paystack checkout opened in a new tab. When you have paid, come back and press "I have paid".')
  })

  const verifyPay = () => run('verify', async () => {
    const { path, body } = verifyPaymentRequest(id)
    const res = await api.post(path, body)
    setDeal(res.data)
    setNotice('Payment confirmed. The deal is now active.')
    loadRepayments()
  })

  const payInstalment = (r) => run(`pay-${r.id}`, async () => {
    await openCheckout(`/api/deals/${id}/repayments/${r.id}/pay`)
    setNotice('Paystack checkout opened in a new tab. When you have paid, press "I have paid" on that instalment.')
  })

  const verifyInstalment = (r) => run(`verify-${r.id}`, async () => {
    const { path, body } = verifyPaymentRequest(id, r.id)
    await api.post(path, body)
    setNotice(`Instalment ${r.installmentNumber ?? ''} confirmed.`)
    loadRepayments()
  })

  if (loading) {
    return <div className="flex h-64 items-center justify-center"><p className="text-slate-500">Loading deal room...</p></div>
  }

  if (!deal) {
    return (
      <div className="bg-white rounded-3xl border border-slate-200 p-12 text-center max-w-lg mx-auto mt-10 shadow-sm">
        <h3 className="text-lg font-semibold text-slate-900 mb-2">Deal Not Found</h3>
        <p className="text-slate-500 mb-6">{error || 'This deal does not exist.'}</p>
        <button onClick={() => navigate(-1)} className="pill-button">Go Back</button>
      </div>
    )
  }

  const isOwner = isSameUser(deal.owner, me)
  const isInvestor = isSameUser(deal.investor, me)
  const canSign = deal.status === 'PENDING_SIGNATURES' && ((isOwner && !deal.ownerSigned) || (isInvestor && !deal.investorSigned))
  const awaitingPayment = deal.status === 'PAYMENT_PENDING'
  const businessName = deal.pitch?.businessName || deal.bid?.pitch?.businessName || 'Business'
  const amount = deal.bid?.amount ?? 0
  const hasCheckout = !!deal.paystackRef
  const charge = checkoutCharge(amount)

  return (
    <div className="max-w-4xl mx-auto pb-12">
      <button onClick={() => navigate(-1)} className="mb-6 text-sm font-medium text-slate-500 hover:text-slate-900">
        &larr; Back to Deals
      </button>

      <div className="bg-white rounded-3xl border border-slate-200 shadow-sm overflow-hidden mb-8">
        <div className="p-8 border-b border-slate-100 bg-slate-50">
          <div className="flex justify-between items-start mb-2">
            <h1 className="text-3xl font-semibold text-slate-900">Deal Room</h1>
            <span className="bg-slate-200 text-slate-800 border border-slate-300 px-3 py-1 rounded-full text-xs font-semibold uppercase tracking-wider">
              {deal.status?.replaceAll('_', ' ')}
            </span>
          </div>
          <p className="text-slate-500">Investment agreement for {businessName}. {STATUS_TEXT[deal.status]}</p>
        </div>

        <div className="p-8">
          {notice && <div className="mb-6 rounded-xl border border-green-200 bg-green-50 p-4 text-sm text-green-800 font-medium">{notice}</div>}
          {error && <div className="mb-6 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700">{error}</div>}

          <div className="grid md:grid-cols-2 gap-12 mb-10">
            <div>
              <h3 className="text-sm font-semibold text-slate-400 uppercase tracking-wider mb-4">Deal Terms</h3>
              <div className="space-y-4">
                <div>
                  <p className="text-sm text-slate-500">Investment Amount</p>
                  <p className="text-xl font-semibold text-slate-900">GH₵ {Number(amount).toLocaleString()}</p>
                </div>
                <div>
                  <p className="text-sm text-slate-500">Return</p>
                  <p className="text-base font-medium text-slate-900">{describeTerms(deal.bid) || 'N/A'}</p>
                </div>
                {deal.platformFee != null && (
                  <div>
                    <p className="text-sm text-slate-500">Platform fee / paid out to the business</p>
                    <p className="text-base font-medium text-slate-900">
                      GH₵ {Number(deal.platformFee).toLocaleString()} / GH₵ {Number(deal.netDisbursementAmount ?? 0).toLocaleString()}
                    </p>
                  </div>
                )}
              </div>
            </div>

            <div>
              <h3 className="text-sm font-semibold text-slate-400 uppercase tracking-wider mb-4">Signatures</h3>
              <div className="space-y-4">
                <Party title="Business Owner" name={deal.owner?.name} signed={deal.ownerSigned} />
                <Party title="Investor" name={deal.investor?.name} signed={deal.investorSigned} />
              </div>
            </div>
          </div>

          <div className="border-t border-slate-100 pt-8">
            <h3 className="text-lg font-semibold text-slate-900 mb-6">Next steps</h3>
            <div className="flex flex-col gap-4 max-w-sm">
              {canSign && (
                <button onClick={sign} disabled={!!busy} className="cta-button">
                  {busy === 'sign' ? 'Signing...' : `Sign agreement as ${isOwner ? 'owner' : 'investor'}`}
                </button>
              )}

              {awaitingPayment && isInvestor && (
                <div className="space-y-3">
                  <button onClick={pay} disabled={!!busy} className="cta-button w-full">
                    {busy === 'pay' ? 'Opening Paystack...' : `Pay GH₵ ${cedis(charge.total)}`}
                  </button>
                  {charge.fee > 0 && (
                    <p className="text-xs text-slate-500">
                      GH₵ {cedis(charge.amount)} investment + GH₵ {cedis(charge.fee)} platform fee (1%, at most GH₵ 100).
                    </p>
                  )}
                  <button onClick={verifyPay} disabled={!!busy} className="pill-button w-full">
                    {busy === 'verify' ? 'Checking payment...' : 'I have paid'}
                  </button>
                  {!hasCheckout && <p className="text-xs text-slate-500">Press Pay first, then come back here once Paystack confirms.</p>}
                </div>
              )}

              {awaitingPayment && isOwner && (
                <div className="p-4 rounded-2xl bg-slate-50 text-slate-600 text-sm border border-slate-200">
                  Waiting for the investor to pay.
                </div>
              )}

              {['ACTIVE', 'COMPLETED'].includes(deal.status) && (
                <div className="p-4 rounded-2xl bg-green-50 text-green-800 text-sm border border-green-200">
                  <p className="font-semibold mb-1">Payment received</p>
                  {deal.paystackRef && <p>Reference: {deal.paystackRef}</p>}
                  <p className="mt-1">
                    {deal.disbursed ? 'Funds paid out to the business.'
                      : deal.transferStatus === 'FAILED' ? 'Payout to the business failed. An admin will retry it.'
                      : 'Payout to the business is in progress.'}
                  </p>
                </div>
              )}
            </div>
          </div>

          {repayments.length > 0 && (
            <div className="border-t border-slate-100 pt-8 mt-8">
              <h3 className="text-lg font-semibold text-slate-900 mb-4">Repayment schedule</h3>
              <table className="w-full text-sm text-left">
                <thead className="text-slate-500">
                  <tr><th className="py-2">#</th><th>Due</th><th>Amount</th><th>Status</th><th /></tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {repayments.map((r) => (
                    <tr key={r.id}>
                      <td className="py-2">{r.installmentNumber}</td>
                      <td>{r.dueDate}</td>
                      <td>GH₵ {Number(r.amount).toLocaleString()}</td>
                      <td>{r.status}</td>
                      <td className="text-right">
                        {isOwner && r.status !== 'COLLECTED' && (
                          <span className="inline-flex gap-2">
                            <button onClick={() => payInstalment(r)} disabled={!!busy}
                              className="rounded-lg bg-slate-900 px-3 py-1 text-xs font-semibold text-white disabled:opacity-50">
                              {busy === `pay-${r.id}` ? 'Opening...' : 'Pay'}
                            </button>
                            <button onClick={() => verifyInstalment(r)} disabled={!!busy}
                              className="rounded-lg border border-slate-300 px-3 py-1 text-xs font-semibold text-slate-700 disabled:opacity-50">
                              {busy === `verify-${r.id}` ? 'Checking...' : 'I have paid'}
                            </button>
                          </span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>

      <DealChat dealId={id} />
    </div>
  )
}

export default DealDetail
