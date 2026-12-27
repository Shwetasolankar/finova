import { useQuery } from '@tanstack/react-query';
import { errorMessage, getData, type DashboardData } from '../lib/api';
import { formatMoney, formatMonth } from '../lib/format';

interface Health { score: number | null; parts: { name: string; points: number; max: number; reason: string }[] }

export function AnalyticsPage() {
  const health = useQuery({ queryKey: ['health'], queryFn: () => getData<Health>('/health-score'), refetchOnMount: 'always' });
  const dash = useQuery({ queryKey: ['dashboard'], queryFn: () => getData<DashboardData>('/dashboard'), refetchOnMount: 'always' });

  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-semibold">Analytics</h1>
      {health.isError && <p role="alert">{errorMessage(health.error)}</p>}
      {health.data && (
        <div className="rounded border p-3">
          <h2 className="text-xl">Financial health score: {health.data.score ?? 'not enough data'}{health.data.score !== null && ' / 100'}</h2>
          {health.data.parts.map((p) => <p key={p.name}>{p.name}: {p.points}/{p.max}. {p.reason}</p>)}
          <p>This is a simple guide, not financial advice.</p>
        </div>
      )}
      {dash.data && (
        <table className="w-full rounded border text-left">
          <thead><tr><th>Month</th><th>Income</th><th>Expense</th><th>Saved</th></tr></thead>
          <tbody>
            {dash.data.monthlyTrend.map((m) => (
              <tr key={m.month}>
                <td>{formatMonth(m.month)}</td>
                {[m.income, m.expense, m.income - m.expense].map((v, i) => <td key={i}>{formatMoney(v, dash.data.currency)}</td>)}
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </div>
  );
}
