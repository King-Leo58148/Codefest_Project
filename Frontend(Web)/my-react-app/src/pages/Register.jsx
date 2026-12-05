import { useState } from 'react'
import { useNavigate, Link } from 'react-router-dom'
import api from '../api'
import { startSession, errorMessage } from '../lib/session'
import { submitGhanaCard, verifyMomo } from '../lib/verification'

function Register() {
  const navigate = useNavigate()
  const [step, setStep] = useState(1)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  
  const [formData, setFormData] = useState({
    name: '',
    email: '',
    password: '',
    confirmPassword: '',
    role: 'OWNER',
    ghanaCardNumber: '',
    ghanaCardImage: null,
    momoNumber: ''
  })

  const updateForm = (field, value) => {
    setFormData(prev => ({ ...prev, [field]: value }))
  }

  const handleRegister = async (e) => {
    e.preventDefault()
    setError('')
    if (formData.password !== formData.confirmPassword) {
      setError('Passwords do not match.')
      return
    }
    setLoading(true)
    try {
      await api.post('/auth/signup', {
        name: formData.name.trim(),
        email: formData.email.trim(),
        password: formData.password,
        confirmPassword: formData.confirmPassword,
        role: formData.role,
      })
      const loginRes = await api.post('/auth/login', { email: formData.email.trim(), password: formData.password })
      await startSession(loginRes.data)
      setStep(2)
    } catch (err) {
      setError(errorMessage(err, 'Registration failed. Please try again.'))
    } finally {
      setLoading(false)
    }
  }

  const handleVerifyGhanaCard = async (e) => {
    e.preventDefault()
    setError('')
    setNotice('')
    if (!formData.ghanaCardImage) {
      setError('Add a clear photo of your Ghana Card.')
      return
    }
    setLoading(true)
    try {
      const { result, message } = await submitGhanaCard(formData.ghanaCardNumber, formData.ghanaCardImage)
      if (result === 'FAILED') {
        setError(message || 'Ghana Card could not be submitted. Check the number (GHA-XXXXXXXXX-X).')
        return
      }
      setNotice(result === 'PENDING'
        ? 'Ghana Card submitted. Our team will review it; you can continue meanwhile.'
        : 'Ghana Card verified.')
      setStep(3)
    } catch (err) {
      setError(errorMessage(err, 'Ghana Card could not be submitted. Please try again.'))
    } finally {
      setLoading(false)
    }
  }

  const handleVerifyMoMo = async (e) => {
    e.preventDefault()
    setError('')
    setLoading(true)
    try {
      const { verified, message } = await verifyMomo(formData.momoNumber)
      if (!verified) {
        setError(message || 'MoMo number not found or inactive.')
        return
      }
      navigate('/dashboard')
    } catch (err) {
      setError(errorMessage(err, 'MoMo verification failed. Please try again.'))
    } finally {
      setLoading(false)
    }
  }

  const skipVerification = () => {
    navigate('/dashboard')
  }

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col items-center justify-center p-4">
      <div className="w-full max-w-md bg-white rounded-3xl p-8 shadow-sm border border-slate-200">
        <div className="mb-6 text-center">
          <h2 className="text-2xl font-semibold text-slate-900">
            {step === 1 ? 'Create an account' : step === 2 ? 'Verify Identity' : 'Verify MoMo'}
          </h2>
          <p className="text-slate-500 mt-2 text-sm">
            {step === 1 ? 'Join the Nkɔso platform today.' : step === 2 ? 'Link your Ghana Card for legal compliance.' : 'Link your MTN Mobile Money account for payments.'}
          </p>
        </div>

        {notice && (
          <div className="mb-6 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">
            {notice}
          </div>
        )}

        {error && (
          <div className="mb-6 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700">
            {error}
          </div>
        )}

        {step === 1 && (
          <form onSubmit={handleRegister} className="space-y-4">
            <div className="flex gap-4 mb-2">
              <button
                type="button"
                onClick={() => updateForm('role', 'OWNER')}
                className={`flex-1 p-3 rounded-xl border-2 text-sm font-medium transition ${
                  formData.role === 'OWNER' 
                    ? 'border-slate-900 bg-slate-900 text-white' 
                    : 'border-slate-200 text-slate-600 hover:border-slate-300'
                }`}
              >
                Business Owner
              </button>
              <button
                type="button"
                onClick={() => updateForm('role', 'INVESTOR')}
                className={`flex-1 p-3 rounded-xl border-2 text-sm font-medium transition ${
                  formData.role === 'INVESTOR' 
                    ? 'border-slate-900 bg-slate-900 text-white' 
                    : 'border-slate-200 text-slate-600 hover:border-slate-300'
                }`}
              >
                Investor
              </button>
            </div>

            <div>
              <label className="block text-sm font-medium text-slate-700 mb-1">Full Legal Name</label>
              <input
                type="text"
                required
                value={formData.name}
                onChange={(e) => updateForm('name', e.target.value)}
                className="w-full rounded-xl border border-slate-200 px-4 py-2.5 text-slate-900 outline-none focus:border-slate-900 focus:ring-2 focus:ring-slate-200"
              />
            </div>

            <div>
              <label className="block text-sm font-medium text-slate-700 mb-1">Email address</label>
              <input
                type="email"
                required
                value={formData.email}
                onChange={(e) => updateForm('email', e.target.value)}
                className="w-full rounded-xl border border-slate-200 px-4 py-2.5 text-slate-900 outline-none focus:border-slate-900 focus:ring-2 focus:ring-slate-200"
              />
            </div>

            <div>
              <label className="block text-sm font-medium text-slate-700 mb-1">Password</label>
              <input
                type="password"
                required
                minLength={8}
                value={formData.password}
                onChange={(e) => updateForm('password', e.target.value)}
                className="w-full rounded-xl border border-slate-200 px-4 py-2.5 text-slate-900 outline-none focus:border-slate-900 focus:ring-2 focus:ring-slate-200"
              />
              <p className="text-xs text-slate-500 mt-1">At least 8 characters.</p>
            </div>

            <div>
              <label className="block text-sm font-medium text-slate-700 mb-1">Confirm password</label>
              <input
                type="password"
                required
                minLength={8}
                value={formData.confirmPassword}
                onChange={(e) => updateForm('confirmPassword', e.target.value)}
                className="w-full rounded-xl border border-slate-200 px-4 py-2.5 text-slate-900 outline-none focus:border-slate-900 focus:ring-2 focus:ring-slate-200"
              />
            </div>

            <button type="submit" disabled={loading} className="cta-button w-full mt-4">
              {loading ? 'Creating...' : 'Create Account'}
            </button>
          </form>
        )}

        {step === 2 && (
          <form onSubmit={handleVerifyGhanaCard} className="space-y-6">
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-1">Ghana Card Number</label>
              <input
                type="text"
                required
                value={formData.ghanaCardNumber}
                onChange={(e) => updateForm('ghanaCardNumber', e.target.value)}
                placeholder="GHA-XXXXXXXXX-X"
                className="w-full rounded-xl border border-slate-200 px-4 py-2.5 text-slate-900 outline-none focus:border-slate-900 focus:ring-2 focus:ring-slate-200"
                placeholder="GHA-XXXXXXXXX-X"
              />
            </div>

            <div>
              <label className="block text-sm font-medium text-slate-700 mb-1">Photo of your Ghana Card</label>
              <input
                type="file"
                accept="image/*"
                required
                onChange={(e) => updateForm('ghanaCardImage', e.target.files?.[0] || null)}
                className="w-full text-sm text-slate-600"
              />
            </div>
            <div className="flex flex-col gap-3">
              <button type="submit" disabled={loading} className="cta-button w-full">
                {loading ? 'Verifying...' : 'Verify Identity'}
              </button>
              <button type="button" onClick={skipVerification} className="text-sm font-medium text-slate-500 hover:text-slate-700">
                Skip for now
              </button>
            </div>
          </form>
        )}

        {step === 3 && (
          <form onSubmit={handleVerifyMoMo} className="space-y-6">
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-1">MTN MoMo Number</label>
              <input
                type="tel"
                required
                value={formData.momoNumber}
                onChange={(e) => updateForm('momoNumber', e.target.value)}
                className="w-full rounded-xl border border-slate-200 px-4 py-2.5 text-slate-900 outline-none focus:border-slate-900 focus:ring-2 focus:ring-slate-200"
              />
            </div>
            <div className="flex flex-col gap-3">
              <button type="submit" disabled={loading} className="cta-button w-full">
                {loading ? 'Verifying...' : 'Verify MoMo & Finish'}
              </button>
              <button type="button" onClick={skipVerification} className="text-sm font-medium text-slate-500 hover:text-slate-700">
                Skip for now
              </button>
            </div>
          </form>
        )}
      </div>

      {step === 1 && (
        <p className="mt-6 text-sm text-slate-500">
          Already have an account?{' '}
          <Link to="/" className="font-semibold text-slate-900 hover:underline">
            Sign in
          </Link>
        </p>
      )}
    </div>
  )
}

export default Register
