import { useQuery } from '@tanstack/react-query';
import { ArrowDownLeft, ArrowUpRight, PiggyBank, Receipt, Target, TrendingUp, Wallet } from 'lucide-react';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { Card } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { ErrorState } from '../components/ui/ErrorState';
import { Skeleton } from '../components/ui/Skeleton';
import { errorMessage, getData, type DashboardData } from '../lib/api';
import { formatDate, formatMoney, formatMonth } from '../lib/format';
import { useAuth } from '../lib/auth';

function StatCard({ icon: Icon, label, value, hint, tone }: { icon: typeof Wallet; label: string; value: string; hint?: string; tone: string }) {
  return (
    <Card className="space-y-2">
      <div className="flex items-center gap-2 text-sm text-muted">
        <span className={`grid h-8 w-8 place-items-center rounded-lg ${tone}`}><Icon className="h-4 w-4" aria-hidden /></span>
        {label}
      </div>
      <p className="text-2xl font-bold tracking-tight">{value}</p>
      {hint && <p className="text-xs text-muted">{hint}</p>}
    </Card>
  );
}

function DashboardSkeleton() {
  return (
    <div aria-label="Loading dashboard" className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {[0, 1, 2, 3].map((i) => <Card key={i} className="space-y-3"><Skeleton className="h-4 w-24" /><Skeleton className="h-8 w-32" /></Card>)}
      </div>
      <Skeleton className="h-64 w-full" />
    </div>
  );
}

export function DashboardPage() {
  const { user } = useAuth();
  const query = useQuery({ queryKey: ['dashboard'], queryFn: () => getData<DashboardData>('/dashboard'), retry: false });

  return (
    <div className="mx-auto max-w-6xl space-y-6">
      <div>
        <h1 className="text-2xl font-bold">Hello, {user?.fullName.split(' ')[0] ?? 'there'}</h1>
        <p className="text-sm text-muted">
          {query.data ? `Your money in ${formatMonth(query.data.month)}` : 'Your money at a glance'}
        </p>
      </div>

      {query.isPending && <DashboardSkeleton />}
      {query.isError && <ErrorState message={errorMessage(query.error)} onRetry={() => query.refetch()} />}
      {query.isSuccess && <DashboardBody data={query.data} />}
    </div>
  );
}

function DashboardBody({ data }: { data: DashboardData }) {
  const money = (n: number) => formatMoney(n, data.currency);
  const hasTrend = data.monthlyTrend.some((m) => m.income > 0 || m.expense > 0);

  return (
    <>
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard icon={Wallet} label="Total balance" value={money(data.totalBalance)} hint="All active wallets" tone="bg-brand-500/10 text-brand-500" />
        <StatCard icon={ArrowDownLeft} label="Income" value={money(data.totalIncome)} hint="This month" tone="bg-teal-500/10 text-teal-500" />
        <StatCard icon={ArrowUpRight} label="Expenses" value={money(data.totalExpense)} hint="This month" tone="bg-danger/10 text-danger" />
        <StatCard
          icon={PiggyBank}
          label="Net savings"
          value={money(data.netSavings)}
          hint={data.savingsRatePercent === null ? 'Savings rate appears once you have income' : `Savings rate ${data.savingsRatePercent}%`}
          tone="bg-brand-500/10 text-brand-500"
        />
      </div>

      <div className="grid gap-4 lg:grid-cols-5">
        <Card className="lg:col-span-3">
          <h2 className="mb-3 flex items-center gap-2 font-semibold"><TrendingUp className="h-4 w-4 text-brand-500" aria-hidden /> Income vs expenses (6 months)</h2>
          {hasTrend ? (
            <div className="h-64" role="img" aria-label="Bar chart of income and expenses for the last 6 months">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.monthlyTrend.map((m) => ({ ...m, label: formatMonth(m.month, true) }))}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="rgb(var(--line))" />
                  <XAxis dataKey="label" tickLine={false} axisLine={false} fontSize={12} />
                  <YAxis tickLine={false} axisLine={false} fontSize={12} width={56} />
                  <Tooltip formatter={(v: number) => money(v)} />
                  <Bar dataKey="income" name="Income" fill="#19C2B0" radius={[4, 4, 0, 0]} />
                  <Bar dataKey="expense" name="Expenses" fill="#7C5CFF" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          ) : (
            <p className="py-10 text-center text-sm text-muted">No income or expenses recorded in the last 6 months.</p>
          )}
        </Card>

        <Card className="lg:col-span-2">
          <h2 className="mb-3 font-semibold">Top spending categories</h2>
          {data.topCategories.length === 0 ? (
            <p className="py-10 text-center text-sm text-muted">No expenses this month.</p>
          ) : (
            <ul className="space-y-3">
              {data.topCategories.map((c) => (
                <li key={c.name} className="space-y-1">
                  <div className="flex justify-between text-sm"><span>{c.name}</span><span className="font-medium">{money(c.total)}</span></div>
                  <div className="h-2 overflow-hidden rounded-full bg-line" role="presentation">
                    <div className="h-full rounded-full" style={{ width: `${Math.min(c.percentOfExpense, 100)}%`, backgroundColor: c.color }} />
                  </div>
                  <p className="text-xs text-muted">{c.percentOfExpense}% of expenses</p>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>

      <Card>
        <h2 className="mb-3 flex items-center gap-2 font-semibold"><Receipt className="h-4 w-4 text-brand-500" aria-hidden /> Recent transactions</h2>
        {data.recentTransactions.length === 0 ? (
          <EmptyState icon={Receipt} title="No transactions yet" description="Transactions you add will show up here. Adding transactions is built in Phase 5." />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="text-xs uppercase text-muted"><tr><th className="py-2">Description</th><th>Category</th><th>Wallet</th><th className="text-right">Amount</th></tr></thead>
              <tbody>
                {data.recentTransactions.map((t) => (
                  <tr key={t.id} className="border-t border-line">
                    <td className="py-2">{t.description ?? t.merchant ?? t.type}</td>
                    <td>{t.categoryName ?? (t.type === 'TRANSFER' ? 'Transfer' : '–')}</td>
                    <td>{t.walletName}</td>
                    <td className={`text-right font-medium ${t.type === 'INCOME' ? 'text-teal-500' : ''}`}>
                      {t.type === 'INCOME' ? '+' : t.type === 'EXPENSE' ? '−' : ''}{money(t.amount)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <div className="grid gap-4 lg:grid-cols-2">
        <Card>
          <h2 className="mb-3 flex items-center gap-2 font-semibold"><Target className="h-4 w-4 text-brand-500" aria-hidden /> Savings goals</h2>
          {data.goals.length === 0 ? (
            <p className="py-6 text-center text-sm text-muted">No active goals yet (goals are built in Phase 8).</p>
          ) : (
            <ul className="space-y-4">
              {data.goals.map((g) => (
                <li key={g.id} className="space-y-1">
                  <div className="flex justify-between text-sm"><span>{g.name}</span><span className="text-muted">{money(g.currentAmount)} / {money(g.targetAmount)}</span></div>
                  <div className="h-2 overflow-hidden rounded-full bg-line" role="progressbar" aria-valuenow={g.progressPercent} aria-valuemin={0} aria-valuemax={100} aria-label={`${g.name} progress`}>
                    <div className="h-full rounded-full bg-teal-500" style={{ width: `${g.progressPercent}%` }} />
                  </div>
                </li>
              ))}
            </ul>
          )}
        </Card>

        <Card>
          <h2 className="mb-3 font-semibold">Upcoming payments (30 days)</h2>
          {data.upcomingPayments.length === 0 ? (
            <p className="py-6 text-center text-sm text-muted">Nothing due soon (subscriptions and EMIs are built in Phase 10).</p>
          ) : (
            <ul className="divide-y divide-line">
              {data.upcomingPayments.map((p, i) => (
                <li key={`${p.name}-${p.dueDate}-${i}`} className="flex items-center justify-between py-2 text-sm">
                  <div>
                    <p>{p.name} <span className="text-xs text-muted">({p.type === 'EMI' ? 'EMI' : 'Subscription'})</span></p>
                    <p className={`text-xs ${p.overdue ? 'text-danger' : 'text-muted'}`}>{p.overdue ? 'Overdue since ' : 'Due '}{formatDate(p.dueDate)}</p>
                  </div>
                  <span className="font-medium">{money(p.amount)}</span>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
    </>
  );
}
