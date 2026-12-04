import { lazy, Suspense } from 'react'
import { BrowserRouter, Routes, Route } from 'react-router-dom'
import Login from './pages/Login'
import Layout from './components/Layout'
import ProtectedRoute from './components/ProtectedRoute'

// Pages load on demand so the first screen stays small.
const Register = lazy(() => import('./pages/Register'))
const Presentation = lazy(() => import('./pages/Presentation'))
const Profile = lazy(() => import('./pages/Profile'))
const Dashboard = lazy(() => import('./pages/Dashboard'))
const Notifications = lazy(() => import('./pages/Notifications'))
const PitchDetail = lazy(() => import('./pages/PitchDetail'))
const MyDeals = lazy(() => import('./pages/MyDeals'))
const DealDetail = lazy(() => import('./pages/DealDetail'))
const PitchReview = lazy(() => import('./pages/PitchReview'))
const UserManagement = lazy(() => import('./pages/UserManagement'))
const DealMonitoring = lazy(() => import('./pages/DealMonitoring'))
const MFIWorkflow = lazy(() => import('./pages/MFIWorkflow'))
const RepaymentTracking = lazy(() => import('./pages/RepaymentTracking'))
const GhanaCardReview = lazy(() => import('./pages/GhanaCardReview'))
const CreatePitch = lazy(() => import('./pages/CreatePitch'))
const MyPitches = lazy(() => import('./pages/MyPitches'))
const ExplorePitches = lazy(() => import('./pages/ExplorePitches'))
const MyBids = lazy(() => import('./pages/MyBids'))

const ADMIN = ['ADMIN']
const OWNER = ['OWNER']
const INVESTOR = ['INVESTOR']
const MEMBER = ['OWNER', 'INVESTOR']

function Loading() {
  return (
    <div className="flex h-64 items-center justify-center">
      <p className="text-slate-500 text-sm">Loading...</p>
    </div>
  )
}

function App() {
  return (
    <BrowserRouter>
      <Suspense fallback={<Loading />}>
        <Routes>
          <Route path="/" element={<Login />} />
          <Route path="/register" element={<Register />} />
          <Route path="/presentation" element={<Presentation />} />
          <Route path="/landing" element={<Presentation />} />

          <Route
            element={
              <ProtectedRoute>
                <Layout />
              </ProtectedRoute>
            }
          >
            <Route path="/dashboard" element={<Dashboard />} />
            <Route path="/profile" element={<Profile />} />
            <Route path="/notifications" element={<Notifications />} />
            <Route path="/pitch/:id" element={<PitchDetail />} />

            <Route element={<ProtectedRoute roles={[...MEMBER, ...ADMIN]} />}>
              <Route path="/deal/:id" element={<DealDetail />} />
            </Route>
            <Route element={<ProtectedRoute roles={MEMBER} />}>
              <Route path="/my-deals" element={<MyDeals />} />
            </Route>

            <Route element={<ProtectedRoute roles={ADMIN} />}>
              <Route path="/pitches" element={<PitchReview />} />
              <Route path="/users" element={<UserManagement />} />
              <Route path="/deals" element={<DealMonitoring />} />
              <Route path="/mfi" element={<MFIWorkflow />} />
              <Route path="/repayments" element={<RepaymentTracking />} />
              <Route path="/verifications" element={<GhanaCardReview />} />
            </Route>

            <Route element={<ProtectedRoute roles={OWNER} />}>
              <Route path="/create-pitch" element={<CreatePitch />} />
              <Route path="/my-pitches" element={<MyPitches />} />
            </Route>

            <Route element={<ProtectedRoute roles={INVESTOR} />}>
              <Route path="/explore" element={<ExplorePitches />} />
              <Route path="/my-bids" element={<MyBids />} />
            </Route>
          </Route>
        </Routes>
      </Suspense>
    </BrowserRouter>
  )
}

export default App
