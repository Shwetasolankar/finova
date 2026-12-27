import type { DashboardData } from '../lib/api';

export const emptyDashboard: DashboardData = {
  currency: 'INR', month: '2026-12', totalBalance: 0, totalIncome: 0, totalExpense: 0, netSavings: 0,
  savingsRatePercent: null, recentTransactions: [], topCategories: [], goals: [], upcomingPayments: [],
  monthlyTrend: ['2026-07', '2026-08', '2026-09', '2026-10', '2026-11', '2026-12'].map((month) => ({ month, income: 0, expense: 0 })),
};

export const filledDashboard: DashboardData = {
  currency: 'INR', month: '2026-12', totalBalance: 6000.5, totalIncome: 50000, totalExpense: 1500.25,
  netSavings: 48499.75, savingsRatePercent: 97,
  recentTransactions: [
    { id: 2, type: 'EXPENSE', amount: 1200.25, description: 'Lunch with team', merchant: null, categoryName: 'Food & Dining', walletName: 'Cash', occurredAt: '2026-12-10T07:00:00Z' },
    { id: 1, type: 'INCOME', amount: 50000, description: 'December salary', merchant: null, categoryName: 'Salary', walletName: 'Bank', occurredAt: '2026-11-30T19:00:00Z' },
  ],
  topCategories: [{ name: 'Food & Dining', color: '#F97316', total: 1200.25, percentOfExpense: 80 }],
  monthlyTrend: ['2026-07', '2026-08', '2026-09', '2026-10', '2026-11', '2026-12'].map((month, i) => ({ month, income: i === 5 ? 50000 : 0, expense: i === 5 ? 1500.25 : 0 })),
  goals: [{ id: 1, name: 'Emergency fund', targetAmount: 100000, currentAmount: 25000, progressPercent: 25, targetDate: '2027-06-01' }],
  upcomingPayments: [
    { type: 'EMI', name: 'Bank loan', amount: 9000, dueDate: '2026-12-10', overdue: true },
    { type: 'SUBSCRIPTION', name: 'Netflix', amount: 649, dueDate: '2026-12-20', overdue: false },
  ],
};
