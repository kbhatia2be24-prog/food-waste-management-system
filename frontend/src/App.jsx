import { lazy } from 'react'
import { Routes, Route, Navigate } from 'react-router-dom'
import { AuthProvider, useAuth } from './context/AuthContext.jsx'
import { AppProvider } from './context/AppContext.jsx'
import { ToastProvider } from './context/ToastContext.jsx'
import { ThemeProvider } from './context/ThemeContext.jsx'
import { MANAGER_SECTIONS, ADMIN_SECTIONS, STUDENT_SECTIONS } from './nav.js'
import ProtectedRoute from './components/ProtectedRoute.jsx'
import Layout from './components/Layout.jsx'
import Login from './pages/Login.jsx'
const StudentPage = lazy(() => import('./pages/student/StudentPage.jsx'))
const TodayBoard = lazy(() => import('./pages/manager/TodayBoard.jsx'))
const ManagerDashboard = lazy(() => import('./pages/manager/ManagerDashboard.jsx'))
const ForecastBoard = lazy(() => import('./pages/manager/ForecastBoard.jsx'))
const WhatIfSimulator = lazy(() => import('./pages/manager/WhatIfSimulator.jsx'))
const DailyEntry = lazy(() => import('./pages/manager/DailyEntry.jsx'))
const MenuEditor = lazy(() => import('./pages/manager/MenuEditor.jsx'))
const Inventory = lazy(() => import('./pages/manager/Inventory.jsx'))
const ManagerDonations = lazy(() => import('./pages/manager/ManagerDonations.jsx'))
const Insights = lazy(() => import('./pages/manager/Insights.jsx'))
const AdminOverview = lazy(() => import('./pages/admin/AdminOverview.jsx'))
const AdminForecast = lazy(() => import('./pages/admin/AdminForecast.jsx'))
const AdminPredictions = lazy(() => import('./pages/admin/AdminPredictions.jsx'))
const AdminAnomalies = lazy(() => import('./pages/admin/AdminAnomalies.jsx'))
const AdminMl = lazy(() => import('./pages/admin/AdminMl.jsx'))
const AdminRecords = lazy(() => import('./pages/admin/AdminRecords.jsx'))
const AdminDonations = lazy(() => import('./pages/admin/AdminDonations.jsx'))
const AdminReports = lazy(() => import('./pages/admin/AdminReports.jsx'))
const SystemHealth = lazy(() => import('./pages/admin/SystemHealth.jsx'))
const AuditLog = lazy(() => import('./pages/admin/AuditLog.jsx'))
const MonthlyReport = lazy(() => import('./pages/shared/MonthlyReport.jsx'))

function HomeRedirect() {
  const { user } = useAuth()
  if (!user) return <Navigate to="/login" replace />
  if (user.role === 'ADMIN') return <Navigate to="/admin" replace />
  if (user.role === 'MESS_MANAGER') return <Navigate to="/manager" replace />
  return <Navigate to="/student" replace />
}

export default function App() {
  return (
    <ThemeProvider>
      <AuthProvider>
        <AppProvider>
          <ToastProvider>
            <Routes>
              <Route path="/login" element={<Login />} />
              <Route path="/" element={<HomeRedirect />} />

              <Route
                path="/student"
                element={
                  <ProtectedRoute role="STUDENT">
                    <Layout sections={STUDENT_SECTIONS} />
                  </ProtectedRoute>
                }
              >
                <Route index element={<StudentPage />} />
                <Route path="history" element={<StudentPage />} />
              </Route>

              <Route
                path="/manager"
                element={
                  <ProtectedRoute role="MESS_MANAGER">
                    <Layout sections={MANAGER_SECTIONS} showDateRange />
                  </ProtectedRoute>
                }
              >
                <Route index element={<Navigate to="today" replace />} />
                <Route path="today" element={<TodayBoard />} />
                <Route path="tomorrow" element={<ManagerDashboard />} />
                <Route path="forecast" element={<ForecastBoard />} />
                <Route path="simulator" element={<WhatIfSimulator />} />
                <Route path="daily-entry" element={<DailyEntry />} />
                <Route path="menu" element={<MenuEditor />} />
                <Route path="inventory" element={<Inventory />} />
                <Route path="donations" element={<ManagerDonations />} />
                <Route path="insights" element={<Insights />} />
                <Route path="monthly-report" element={<MonthlyReport scope="manager" />} />
              </Route>

              <Route
                path="/admin"
                element={
                  <ProtectedRoute role="ADMIN">
                    <Layout sections={ADMIN_SECTIONS} showDateRange showMessSelector />
                  </ProtectedRoute>
                }
              >
                <Route index element={<Navigate to="overview" replace />} />
                <Route path="overview" element={<AdminOverview />} />
                <Route path="forecast" element={<AdminForecast />} />
                <Route path="predictions" element={<AdminPredictions />} />
                <Route path="anomalies" element={<AdminAnomalies />} />
                <Route path="ml" element={<AdminMl />} />
                <Route path="records" element={<AdminRecords />} />
                <Route path="donations" element={<AdminDonations />} />
                <Route path="reports" element={<AdminReports />} />
                <Route path="system-health" element={<SystemHealth />} />
                <Route path="audit-log" element={<AuditLog />} />
                <Route path="monthly-report" element={<MonthlyReport scope="admin" />} />
              </Route>

              <Route path="*" element={<Navigate to="/" replace />} />
            </Routes>
          </ToastProvider>
        </AppProvider>
      </AuthProvider>
    </ThemeProvider>
  )
}
