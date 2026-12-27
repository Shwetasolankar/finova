import { useQuery } from '@tanstack/react-query';
import { errorMessage, getData } from '../lib/api';

interface Insight { level: 'GOOD' | 'INFO' | 'WARNING'; text: string }
const color = { GOOD: 'text-green-600', INFO: '', WARNING: 'text-amber-600' };

export function InsightsPage() {
  const insights = useQuery({ queryKey: ['insights'], queryFn: () => getData<Insight[]>('/insights'), refetchOnMount: 'always' });
  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-semibold">Insights</h1>
      {insights.isLoading && <p>Loading…</p>}
      {insights.isError && <p role="alert">{errorMessage(insights.error)}</p>}
      {insights.data?.length === 0 && <p>Nothing to report yet.</p>}
      {insights.data?.map((i) => <p key={i.text} className={`rounded border p-3 ${color[i.level]}`}>{i.text}</p>)}
    </div>
  );
}
