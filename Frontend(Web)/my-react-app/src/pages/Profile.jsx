import { useState, useEffect } from 'react'
import { Shield, CheckCircle2, Clock, Save } from 'lucide-react'
import api from '../api'
import { refreshUser, errorMessage, isAdmin } from '../lib/session'
import { submitGhanaCard, verifyMomo } from '../lib/verification'

const input = 'w-full rounded-xl border border-slate-200 px-4 py-2.5 text-slate-900 outline-none focus:border-slate-900 focus:ring-2 focus:ring-slate-200'

function Banner({ kind, children }) {
  if (!children) return null
  const style = kind === 'error'
    ? 'border-red-200 bg-red-50 text-red-700'
    : 'border-green-200 bg-green-50 text-green-800'
  return <div className={`rounded-xl border p-3 text-sm ${style}`}>{children}</div>
}

function Section({ title, children }) {
  return (
    <section className="bg-white rounded-3xl border border-slate-200 p-6 shadow-sm space-y-4">
      <h3 className="text-lg font-semibold text-slate-900">{title}</h3>
      {children}
    </section>
  )
}

function Profile() {
  const [user, setUser] = useState(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState('')

  const [details, setDetails] = useState({ name: '', momoNumber: '' })
  const [passwords, setPasswords] = useState({ currentPassword: '', newPassword: '', confirmPassword: '' })
  const [card, setCard] = useState({ number: '', image: null })
  const [busy, setBusy] = useState('')
  const [messages, setMessages] = useState({})

  const say = (section, kind, text) => setMessages((m) => ({ ...m, [section]: { kind, text } }))

  const load = async () => {
    try {
      const fresh = await refreshUser()
      setUser(fresh)
      setDetails({ name: fresh.name || '', momoNumber: fresh.momoNumber || '' })
      setCard((c) => ({ ...c, number: fresh.ghanaCardNumber || '' }))
    } catch (err) {
      setLoadError(errorMessage(err, 'Could not load your profile.'))
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    load()
  }, [])

  const run = async (section, fn) => {
    setBusy(section)
    setMessages((m) => ({ ...m, [section]: null }))
    try {
      await fn()
    } catch (err) {
      say(section, 'error', errorMessage(err, err.message || 'Something went wrong.'))
    } finally {
      setBusy('')
    }
  }

  const saveDetails = (e) => {
    e.preventDefault()
    run('details', async () => {
      await api.patch('/api/profile', { name: details.name.trim() })
      await load()
      say('details', 'ok', 'Profile saved.')
    })
  }

  const savePassword = (e) => {
    e.preventDefault()
    run('password', async () => {
      if (passwords.newPassword.length < 8) throw new Error('The new password must be at least 8 characters.')
      if (passwords.newPassword !== passwords.confirmPassword) throw new Error('The new passwords do not match.')
      await api.patch('/api/profile', passwords)
      setPasswords({ currentPassword: '', newPassword: '', confirmPassword: '' })
      say('password', 'ok', 'Password changed.')
    })
  }

  const sendCard = (e) => {
    e.preventDefault()
    run('card', async () => {
      if (!card.image) throw new Error('Choose a photo of your Ghana Card.')
      const { result, message } = await submitGhanaCard(card.number, card.image)
      await load()
      if (result === 'FAILED') throw new Error(message || 'Ghana Card verification failed.')
      say('card', 'ok', result === 'PENDING'
        ? 'Submitted. An admin will review your card; you will be notified when it is approved.'
        : 'Ghana Card verified.')
    })
  }

  const checkMomo = (e) => {
    e.preventDefault()
    run('momo', async () => {
      const { verified, message } = await verifyMomo(details.momoNumber)
      await load()
      if (!verified) throw new Error(message || 'MoMo number could not be verified.')
      say('momo', 'ok', 'MoMo number verified.')
    })
  }

  if (loading) return <div className="p-10 text-center text-slate-500">Loading profile...</div>
  if (!user) return <div className="max-w-xl mx-auto"><Banner kind="error">{loadError}</Banner></div>

  const cardState = user.ghanaCardVerified ? 'VERIFIED' : user.ghanaCardStatus
  const msg = (section) => messages[section] && <Banner kind={messages[section].kind}>{messages[section].text}</Banner>

  return (
    <div className="max-w-3xl mx-auto space-y-6 pb-12">
      <div>
        <h2 className="text-2xl font-semibold text-slate-900">Profile & Verification</h2>
        <p className="text-slate-500 text-sm mt-1">{user.email} · {user.role}</p>
      </div>

      <Section title="Your details">
        {msg('details')}
        <form onSubmit={saveDetails} className="space-y-3">
          <label className="block text-sm font-medium text-slate-700">Full name
            <input required className={input} value={details.name} onChange={(e) => setDetails({ ...details, name: e.target.value })} />
          </label>
          <button type="submit" disabled={!!busy} className="cta-button inline-flex items-center gap-2">
            <Save size={16} /> {busy === 'details' ? 'Saving...' : 'Save'}
          </button>
        </form>
      </Section>

      {!isAdmin(user.role) && (
        <>
          <Section title="Ghana Card">
            <p className="text-sm flex items-center gap-2">
              {cardState === 'VERIFIED' && <><CheckCircle2 size={16} className="text-green-600" /> Verified</>}
              {cardState === 'PENDING' && <><Clock size={16} className="text-amber-600" /> Waiting for admin review</>}
              {cardState === 'REJECTED' && <><Shield size={16} className="text-red-600" /> Rejected. Please submit a clearer photo.</>}
              {!cardState && <><Shield size={16} className="text-slate-400" /> Not verified. You need this before you can bid or pitch.</>}
            </p>
            {msg('card')}
            {cardState !== 'VERIFIED' && cardState !== 'PENDING' && (
              <form onSubmit={sendCard} className="space-y-3">
                <label className="block text-sm font-medium text-slate-700">Card number
                  <input required placeholder="GHA-123456789-0" className={input} value={card.number}
                    onChange={(e) => setCard({ ...card, number: e.target.value })} />
                </label>
                <label className="block text-sm font-medium text-slate-700">Photo of the card
                  <input required type="file" accept="image/*" className="w-full text-sm text-slate-600"
                    onChange={(e) => setCard({ ...card, image: e.target.files?.[0] || null })} />
                </label>
                <button type="submit" disabled={!!busy} className="cta-button">
                  {busy === 'card' ? 'Uploading...' : 'Submit for review'}
                </button>
              </form>
            )}
          </Section>

          <Section title="Mobile Money">
            <p className="text-sm flex items-center gap-2">
              {user.momoVerified
                ? <><CheckCircle2 size={16} className="text-green-600" /> {user.momoNumber} is verified</>
                : <><Shield size={16} className="text-slate-400" /> Not verified. Payouts and repayments use this number.</>}
            </p>
            {msg('momo')}
            <form onSubmit={checkMomo} className="space-y-3">
              <label className="block text-sm font-medium text-slate-700">MTN MoMo number
                <input required placeholder="0241234567" className={input} value={details.momoNumber}
                  onChange={(e) => setDetails({ ...details, momoNumber: e.target.value })} />
              </label>
              <button type="submit" disabled={!!busy} className="cta-button">
                {busy === 'momo' ? 'Checking...' : user.momoVerified ? 'Change and verify' : 'Verify'}
              </button>
            </form>
          </Section>
        </>
      )}

      <Section title="Change password">
        {msg('password')}
        <form onSubmit={savePassword} className="space-y-3">
          {[['currentPassword', 'Current password'], ['newPassword', 'New password'], ['confirmPassword', 'Confirm new password']].map(([field, label]) => (
            <label key={field} className="block text-sm font-medium text-slate-700">{label}
              <input required type="password" className={input} value={passwords[field]}
                onChange={(e) => setPasswords({ ...passwords, [field]: e.target.value })} />
            </label>
          ))}
          <button type="submit" disabled={!!busy} className="cta-button">
            {busy === 'password' ? 'Saving...' : 'Change password'}
          </button>
        </form>
      </Section>
    </div>
  )
}

export default Profile
