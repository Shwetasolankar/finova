import { Route, Routes } from 'react-router-dom';
import { AppLayout } from './layouts/AppLayout';
import { NAV_ITEMS } from './layouts/nav';
import { ProtectedRoute } from './layouts/ProtectedRoute';
import { BudgetsPage } from './pages/BudgetsPage';
import { GoalsPage } from './pages/GoalsPage';
import { GroupsPage } from './pages/GroupsPage';
import { InsightsPage } from './pages/InsightsPage';
import { DebtsPage, SubscriptionsPage } from './pages/DebtsPage';
import { AnalyticsPage } from './pages/AnalyticsPage';
import { DashboardPage } from './pages/DashboardPage';
import { ModulePage } from './pages/ModulePage';
import { SettingsPage } from './pages/settings/SettingsPage';
import { TransactionsPage } from './pages/transactions/TransactionsPage';
import { WalletsPage } from './pages/wallets/WalletsPage';
import { ForgotPasswordPage } from './pages/auth/ForgotPasswordPage';
import { LoginPage } from './pages/auth/LoginPage';
import { RegisterPage } from './pages/auth/RegisterPage';
import { ResetPasswordPage } from './pages/auth/ResetPasswordPage';
import { VerifyEmailPage } from './pages/auth/VerifyEmailPage';

/** Screens that are built. Everything else shows the honest "not built yet" page. */
const BUILT = new Set(['/', '/budgets', '/goals', '/analytics', '/groups', '/debts', '/subscriptions', '/insights', '/settings', '/transactions', '/wallets']);

export function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />
      <Route path="/verify-email" element={<VerifyEmailPage />} />

      <Route element={<ProtectedRoute />}>
        <Route element={<AppLayout />}>
          <Route index element={<DashboardPage />} />
          <Route path="/settings" element={<SettingsPage />} />
          <Route path="/transactions" element={<TransactionsPage />} />
          <Route path="/wallets" element={<WalletsPage />} />
          <Route path="/budgets" element={<BudgetsPage />} />
          <Route path="/goals" element={<GoalsPage />} />
          <Route path="/groups" element={<GroupsPage />} />
          <Route path="/insights" element={<InsightsPage />} />
          <Route path="/debts" element={<DebtsPage />} />
          <Route path="/subscriptions" element={<SubscriptionsPage />} />
          <Route path="/analytics" element={<AnalyticsPage />} />
          {NAV_ITEMS.filter((i) => !BUILT.has(i.path)).map((item) => (
            <Route key={item.path} path={item.path} element={<ModulePage item={item} />} />
          ))}
          <Route path="*" element={<ModulePage item={{ ...NAV_ITEMS[0], label: 'Page not found', phase: 0, summary: 'That address does not exist.' }} />} />
        </Route>
      </Route>
    </Routes>
  );
}
