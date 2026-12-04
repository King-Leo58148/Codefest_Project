import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import api from '../api'
import { errorMessage } from '../lib/session'

const INDUSTRIES = [
  ['FOOD_AND_BEVERAGE', 'Food & Beverage'], ['RETAIL', 'Retail'], ['AGRICULTURE', 'Agriculture'],
  ['TRANSPORT', 'Transport'], ['FASHION', 'Fashion'], ['BEAUTY_AND_COSMETICS', 'Beauty & Cosmetics'],
  ['CONSTRUCTION', 'Construction'], ['EDUCATION', 'Education'], ['HEALTH', 'Health'],
  ['SUSTAINABILITY', 'Sustainability'], ['FITNESS', 'Fitness'], ['TECHNOLOGY', 'Technology'],
  ['ENTERTAINMENT', 'Entertainment'], ['HOSPITALITY', 'Hospitality'], ['MANUFACTURING', 'Manufacturing'],
  ['OTHER', 'Other'],
]

const OFFERS = [
  ['EQUITY', 'Equity (% of the business)'],
  ['REVENUE_SHARE', 'Revenue share (% of monthly income)'],
  ['FIXED', 'Fixed return (GH₵)'],
]

const MAX_VIDEO_SECONDS = 60

const input = 'w-full rounded-xl border border-slate-200 px-4 py-2.5 text-slate-900 outline-none focus:border-slate-900 focus:ring-2 focus:ring-slate-200'

function Field({ label, hint, children }) {
  return (
    <div>
      <label className="block text-sm font-medium text-slate-700 mb-1">{label}</label>
      {children}
      {hint && <p className="text-xs text-slate-500 mt-1">{hint}</p>}
    </div>
  )
}

function videoDuration(file) {
  return new Promise((resolve) => {
    const video = document.createElement('video')
    video.preload = 'metadata'
    video.onloadedmetadata = () => {
      URL.revokeObjectURL(video.src)
      resolve(video.duration)
    }
    video.onerror = () => resolve(null)
    video.src = URL.createObjectURL(file)
  })
}

function CreatePitch() {
  const navigate = useNavigate()
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [done, setDone] = useState(false)
  const [form, setForm] = useState({
    businessName: '',
    shortDescription: '',
    description: '',
    industry: 'OTHER',
    location: '',
    monthlyIncome: '',
    amountNeeded: '',
    minimumInvestment: '',
    offerType: 'EQUITY',
    offerValue: '',
  })
  const [video, setVideo] = useState(null)
  const [image, setImage] = useState(null)

  const update = (field) => (e) => setForm((prev) => ({ ...prev, [field]: e.target.value }))

  const handleSubmit = async (e) => {
    e.preventDefault()
    setError('')
    if (!video) {
      setError('A pitch video of up to 60 seconds is required.')
      return
    }
    const seconds = await videoDuration(video)
    if (seconds != null && seconds > MAX_VIDEO_SECONDS) {
      setError('The pitch video must be 60 seconds or less.')
      return
    }

    const number = (value) => (value === '' ? null : Number(value))
    const data = {
      ...form,
      businessName: form.businessName.trim(),
      description: form.description.trim(),
      shortDescription: form.shortDescription.trim() || null,
      location: form.location.trim() || null,
      monthlyIncome: number(form.monthlyIncome),
      amountNeeded: number(form.amountNeeded),
      minimumInvestment: number(form.minimumInvestment),
      offerValue: number(form.offerValue),
    }

    const body = new FormData()
    body.append('data', new Blob([JSON.stringify(data)], { type: 'application/json' }))
    body.append('video', video)
    if (image) body.append('image', image)

    setLoading(true)
    try {
      await api.post('/api/pitches', body)
      setDone(true)
    } catch (err) {
      setError(errorMessage(err, 'Failed to create pitch. Please check your inputs and try again.'))
    } finally {
      setLoading(false)
    }
  }

  if (done) {
    return (
      <div className="max-w-xl mx-auto bg-white rounded-3xl border border-slate-200 p-10 text-center shadow-sm">
        <h2 className="text-xl font-semibold text-slate-900 mb-2">Pitch submitted</h2>
        <p className="text-slate-500 text-sm mb-6">An admin will review it before investors can see it.</p>
        <button onClick={() => navigate('/my-pitches')} className="cta-button">Go to my pitches</button>
      </div>
    )
  }

  return (
    <div className="max-w-3xl mx-auto space-y-6 pb-12">
      <div>
        <h2 className="text-2xl font-semibold text-slate-900">Create a New Pitch</h2>
        <p className="text-slate-500 text-sm mt-1">Submit your business for funding on the Nkɔso platform.</p>
      </div>

      {error && (
        <div className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700">{error}</div>
      )}

      <form onSubmit={handleSubmit} className="bg-white rounded-3xl border border-slate-200 p-8 shadow-sm space-y-5">
        <Field label="Business name">
          <input required className={input} value={form.businessName} onChange={update('businessName')} />
        </Field>
        <Field label="One-line summary" hint="Shown on pitch cards.">
          <input className={input} maxLength={160} value={form.shortDescription} onChange={update('shortDescription')} />
        </Field>
        <Field label="Description">
          <textarea required rows={5} className={input} value={form.description} onChange={update('description')} />
        </Field>
        <div className="grid sm:grid-cols-2 gap-5">
          <Field label="Industry">
            <select className={input} value={form.industry} onChange={update('industry')}>
              {INDUSTRIES.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
          </Field>
          <Field label="Location">
            <input className={input} value={form.location} onChange={update('location')} />
          </Field>
          <Field label="Monthly income (GH₵)">
            <input required type="number" min="0" step="0.01" className={input} value={form.monthlyIncome} onChange={update('monthlyIncome')} />
          </Field>
          <Field label="Amount needed (GH₵)">
            <input required type="number" min="1" step="0.01" className={input} value={form.amountNeeded} onChange={update('amountNeeded')} />
          </Field>
          <Field label="Minimum investment (GH₵)">
            <input type="number" min="0" step="0.01" className={input} value={form.minimumInvestment} onChange={update('minimumInvestment')} />
          </Field>
          <Field label="What you offer investors">
            <select className={input} value={form.offerType} onChange={update('offerType')}>
              {OFFERS.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
          </Field>
          <Field label={form.offerType === 'FIXED' ? 'Fixed return (GH₵)' : 'Percentage offered'}>
            <input required type="number" min="0" step="0.01" max={form.offerType === 'FIXED' ? undefined : 100}
              className={input} value={form.offerValue} onChange={update('offerValue')} />
          </Field>
        </div>
        <Field label="Pitch video" hint="Required, 60 seconds or less.">
          <input required type="file" accept="video/*" className="w-full text-sm text-slate-600"
            onChange={(e) => setVideo(e.target.files?.[0] || null)} />
        </Field>
        <Field label="Cover image" hint="Optional.">
          <input type="file" accept="image/*" className="w-full text-sm text-slate-600"
            onChange={(e) => setImage(e.target.files?.[0] || null)} />
        </Field>
        <button type="submit" disabled={loading} className="cta-button w-full">
          {loading ? 'Uploading...' : 'Submit pitch for review'}
        </button>
      </form>
    </div>
  )
}

export default CreatePitch
