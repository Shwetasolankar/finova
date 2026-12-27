import {
  BarChart3, Bell, Landmark, LayoutDashboard, PiggyBank, Repeat, Settings, Sparkles,
  Target, Users, Wallet, ArrowLeftRight, type LucideIcon,
} from 'lucide-react';

export interface NavItem {
  path: string;
  label: string;
  icon: LucideIcon;
  /** Build phase (see PROJECT_PLAN.md) in which the screen is implemented. 0 = already available. */
  phase: number;
  summary: string;
}

export const NAV_ITEMS: NavItem[] = [
  { path: '/', label: 'Dashboard', icon: LayoutDashboard, phase: 0, summary: 'Your balance, spending and goals in one place.' },
  { path: '/transactions', label: 'Transactions', icon: ArrowLeftRight, phase: 0, summary: 'Record, search and filter income and expenses.' },
  { path: '/wallets', label: 'Wallets', icon: Wallet, phase: 0, summary: 'Cash, bank, UPI and card balances with safe transfers.' },
  { path: '/budgets', label: 'Budgets', icon: PiggyBank, phase: 0, summary: 'Set spending limits and get alerts before you cross them.' },
  { path: '/goals', label: 'Savings goals', icon: Target, phase: 0, summary: 'Track progress toward what you are saving for.' },
  { path: '/analytics', label: 'Analytics', icon: BarChart3, phase: 0, summary: 'Trends, cash flow and your financial health score.' },
  { path: '/groups', label: 'Shared expenses', icon: Users, phase: 0, summary: 'Split costs with friends and settle up.' },
  { path: '/debts', label: 'Debts & EMI', icon: Landmark, phase: 0, summary: 'Money lent or borrowed, with installment schedules.' },
  { path: '/subscriptions', label: 'Subscriptions', icon: Repeat, phase: 0, summary: 'Renewals and monthly subscription spending.' },
  { path: '/insights', label: 'Insights', icon: Sparkles, phase: 0, summary: 'Explained recommendations based on your own transactions.' },
  { path: '/notifications', label: 'Notifications', icon: Bell, phase: 14, summary: 'Budget alerts and payment reminders.' },
  { path: '/settings', label: 'Settings', icon: Settings, phase: 0, summary: 'Profile, security and preferences.' },
];
