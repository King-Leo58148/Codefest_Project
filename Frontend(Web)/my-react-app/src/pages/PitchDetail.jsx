import { useState, useEffect } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import { MapPin, ArrowLeft } from 'lucide-react'
import api from '../api'
import { currentUser, isInvestor, errorMessage } from '../lib/session'
import { isSameUser } from '../lib/identity'
import TermsForm from '../components/bids/TermsForm'
import BidActions from '../components/bids/BidActions'
import { describeTerms } from '../components/bids/terms'
import BlurFade from '../components/magic/BlurFade'

function PitchDetail() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [pitch, setPitch] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const me = currentUser()
  const [bids, setBids] = useState([])
  const [bidSuccess, setBidSuccess] = useState('')

  useEffect(() => {
    let cancelled = false
    async function fetchPitch() {
      try {
        const response = await api.get(`/api/pitches/${id}`)
        if (cancelled) return
        setPitch(response.data)
        if (isSameUser(response.data.owner, me)) {
          const bidRes = await api.get(`/api/pitches/${id}/bids`)
          if (!cancelled) setBids(bidRes.data || [])
        }
      } catch (err) {
        if (!cancelled) setError(errorMessage(err, 'Failed to load pitch details.'))
      } finally {
        if (!cancelled) setLoading(false)
      }
    }
    fetchPitch()
    return () => { cancelled = true }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id])

  const isMine = isSameUser(pitch?.owner, me)
  const canBid = !!me && !isMine && isInvestor(me.role) && pitch?.status === 'LIVE'

  const placeBid = async (payload) => {
    try {
      await api.post(`/api/pitches/${id}/bids`, payload)
      setBidSuccess('Your bid has been sent to the business owner.')
      setTimeout(() => navigate('/my-bids'), 2000)
    } catch (err) {
      throw new Error(errorMessage(err, 'Failed to place bid.'), { cause: err })
    }
  }

  const bidChanged = (updated) => {
    setBids((prev) => prev.map((b) => (b.id === updated.id ? { ...b, ...updated } : b)))
    if (updated.status === 'ACCEPTED') navigate('/my-deals')
  }

  if (loading) {
    return (
      <div className="flex h-64 items-center justify-center flex-col gap-3">
        <div className="spinner" />
        <p className="text-slate-400 text-sm">Loading pitch details...</p>
      </div>
    )
  }

  if (error || !pitch) {
    return (
      <div className="bg-white rounded-3xl border border-slate-200 p-12 text-center max-w-lg mx-auto mt-10 shadow-sm">
        <h3 className="text-lg font-semibold text-slate-900 mb-2">Pitch Not Found</h3>
        <p className="text-slate-500 mb-6">{error || 'This pitch does not exist or has been removed.'}</p>
        <button onClick={() => navigate(-1)} className="pill-button">
          Go Back
        </button>
      </div>
    )
  }

  return (
    <div className="max-w-5xl mx-auto pb-12">
      <BlurFade delay={0}>
        <button
          onClick={() => navigate(-1)}
          className="mb-5 flex items-center gap-2 text-sm font-medium text-slate-500 hover:text-slate-900 transition-colors"
        >
          <ArrowLeft size={15} /> Back
        </button>
      </BlurFade>

      <div className="grid lg:grid-cols-3 gap-8">
        <div className="lg:col-span-2 space-y-6">
          <div className="bg-white rounded-3xl border border-slate-200 p-8 shadow-sm">
            <div className="flex items-start justify-between mb-6">
              <div>
                <div className="flex flex-wrap gap-2 mb-3">
                  <span className="inline-flex items-center px-3 py-1 rounded-md text-xs font-semibold bg-slate-100 text-slate-600 border border-slate-200">
                    {pitch.industry || 'General'}
                  </span>
                  <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-md text-xs font-semibold bg-slate-100 text-slate-600 border border-slate-200">
                    <MapPin size={14} />
                    {pitch.location || 'Location Not Specified'}
                  </span>
                  <span className="inline-flex items-center px-3 py-1 rounded-md text-xs font-semibold bg-slate-100 text-slate-600 border border-slate-200">
                    {pitch.status}
                  </span>
                </div>
                <h1 className="text-3xl font-semibold text-slate-900 mb-2">{pitch.businessName}</h1>
              </div>
            </div>

            <div className="prose prose-slate max-w-none">
              <h3 className="text-lg font-semibold text-slate-900 mb-3">About the Business</h3>
              <p className="text-slate-600 leading-relaxed whitespace-pre-wrap">{pitch.description}</p>
              
              <div className="my-8 h-px bg-slate-100"></div>
              
              <h3 className="text-lg font-semibold text-slate-900 mb-3">What the owner offers</h3>
              <div className="bg-slate-50 rounded-xl p-5 border border-slate-100">
                <p className="text-slate-700">{describeTerms({ returnType: pitch.offerType, returnValue: pitch.offerValue }) || 'Not specified'}</p>
              </div>
              {pitch.videoUrl && (
                <video src={pitch.videoUrl} controls className="mt-6 w-full rounded-xl border border-slate-200" />
              )}
            </div>
          </div>
          
          <div className="bg-white rounded-3xl border border-slate-200 p-6 shadow-sm">
            <h3 className="text-lg font-semibold text-slate-900 mb-4">Owner Information</h3>
            <div className="flex items-center gap-4">
              <div className="w-12 h-12 rounded-full bg-slate-100 flex items-center justify-center text-slate-700 font-semibold text-lg border border-slate-200">
                {pitch.owner?.name?.charAt(0) || '?'}
              </div>
              <div>
                <p className="font-medium text-slate-900">{pitch.owner?.name}</p>
                {pitch.owner?.ghanaCardVerified && (
                  <div className="mt-1">
                    <span className="bg-green-50 text-green-700 border border-green-200 px-2 py-0.5 rounded text-[10px] uppercase font-semibold">Identity Verified</span>
                  </div>
                )}
              </div>
            </div>
          </div>
        </div>

        <div className="lg:col-span-1">
          <div className="bg-white rounded-3xl border border-slate-200 p-6 shadow-sm sticky top-24">
            <div className="text-center mb-6">
              <p className="text-sm font-medium text-slate-500 mb-1">Funding Goal</p>
              <h2 className="text-3xl font-semibold text-slate-900">
                GH₵ {pitch.amountNeeded?.toLocaleString()}
              </h2>
            </div>
            
            <div className="space-y-4 mb-8">
              <div className="flex items-center justify-between text-sm">
                <span className="text-slate-500">Raised so far</span>
                <span className="font-medium text-slate-900">GH₵ {(pitch.amountRaised || 0).toLocaleString()}</span>
              </div>
              <div className="flex items-center justify-between text-sm">
                <span className="text-slate-500">Monthly income</span>
                <span className="font-medium text-slate-900">GH₵ {(pitch.monthlyIncome || 0).toLocaleString()}</span>
              </div>
              <div className="flex items-center justify-between text-sm">
                <span className="text-slate-500">Created</span>
                <span className="font-medium text-slate-900">{pitch.createdAt ? new Date(pitch.createdAt).toLocaleDateString() : 'N/A'}</span>
              </div>
              <div className="flex items-center justify-between text-sm">
                <p className="text-slate-500">Platform Fee</p>
                <p className="font-medium text-slate-900">1% (max GH₵ 100)</p>
              </div>
            </div>

            {canBid && (
              <div className="pt-6 border-t border-slate-100">
                <h3 className="font-semibold text-slate-900 mb-4">Make an offer</h3>
                {bidSuccess ? (
                  <div className="bg-green-50 text-green-700 border border-green-200 p-3 rounded-xl text-sm">{bidSuccess}</div>
                ) : (
                  <TermsForm submitLabel="Place bid" busyLabel="Placing bid..." onSubmit={placeBid} />
                )}
              </div>
            )}

            {!canBid && !isMine && (
              <div className="pt-4 border-t border-slate-100 text-center">
                <p className="text-sm text-slate-500">
                  {pitch.status !== 'LIVE' ? 'This pitch is not accepting bids.' : 'Only investors can place bids.'}
                </p>
              </div>
            )}

            {isMine && (
              <div className="pt-6 border-t border-slate-100">
                <h3 className="font-semibold text-slate-900 mb-3">Bids on your pitch</h3>
                {bids.length === 0 && <p className="text-sm text-slate-500">No bids yet.</p>}
                <ul className="space-y-4">
                  {bids.map((bid) => (
                    <li key={bid.id} className="rounded-xl border border-slate-200 p-3">
                      <div className="flex justify-between text-sm">
                        <span className="font-medium text-slate-900">{bid.investor?.name || 'Investor'}</span>
                        <span className="text-xs font-semibold text-slate-500">{bid.status}</span>
                      </div>
                      <p className="text-sm text-slate-700 mt-1">GH₵ {Number(bid.amount).toLocaleString()} for {describeTerms(bid)}</p>
                      {bid.note && <p className="text-xs text-slate-500 mt-1">“{bid.note}”</p>}
                      <BidActions bid={bid} me={me} onChange={bidChanged} />
                    </li>
                  ))}
                </ul>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  )
}

export default PitchDetail
