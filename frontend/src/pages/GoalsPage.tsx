import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { deleteData, errorMessage, getData, postData } from '../lib/api';

interface Goal { id: number; name: string; target: number; saved: number; targetDate: string | null }
const input = 'rounded border bg-transparent p-2';

export function GoalsPage() {
  const qc = useQueryClient();
  const goals = useQuery({ queryKey: ['goals'], queryFn: () => getData<Goal[]>('/goals') });
  const [name, setName] = useState('');
  const [target, setTarget] = useState('');
  const [date, setDate] = useState('');
  const [amounts, setAmounts] = useState<Record<number, string>>({});
  const [error, setError] = useState('');

  async function run(action: () => Promise<unknown>) {
    setError('');
    try {
      await action();
      await Promise.all(['goals', 'dashboard', 'health'].map((k) => qc.invalidateQueries({ queryKey: [k] })));
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-semibold">Savings goals</h1>
      <p>This only tracks your savings. Wallet balances do not change.</p>
      {error && <p role="alert" className="text-red-500">{error}</p>}
      <div className="flex flex-wrap gap-2">
        <input aria-label="Goal name" className={input} placeholder="Goal name" maxLength={100} value={name} onChange={(e) => setName(e.target.value)} />
        <input aria-label="Target amount" className={input} type="number" placeholder="Target amount" value={target} onChange={(e) => setTarget(e.target.value)} />
        <input aria-label="Target date" className={input} type="date" value={date} onChange={(e) => setDate(e.target.value)} />
        <button className={input} disabled={!name.trim() || !(Number(target) > 0)} onClick={() => run(async () => {
          await postData('/goals', { name, target: Number(target), targetDate: date || null });
          setName(''); setTarget(''); setDate('');
        })}>Add goal</button>
      </div>
      {goals.isError && <p role="alert">{errorMessage(goals.error)}</p>}
      {goals.data?.length === 0 && <p>No goals yet.</p>}
      {goals.data?.map((g) => {
        const value = Number(amounts[g.id]);
        const move = (sign: number) => run(async () => {
          await postData(`/goals/${g.id}/money`, { amount: sign * value });
          setAmounts((a) => ({ ...a, [g.id]: '' }));
        });
        return (
          <div key={g.id} className="space-y-2 rounded border p-3">
            <div className="flex justify-between">
              <span>{g.name}{g.targetDate ? ` (by ${g.targetDate})` : ''}</span>
              <button onClick={() => window.confirm('Delete this goal?') && run(() => deleteData(`/goals/${g.id}`))}>Delete</button>
            </div>
            <progress className="w-full" max={g.target} value={Math.min(g.saved, g.target)} />
            <p>{g.saved} / {g.target}{g.saved >= g.target ? ' · Goal reached' : ''}</p>
            <input aria-label={`Amount for ${g.name}`} className={input} type="number" placeholder="Amount" value={amounts[g.id] ?? ''} onChange={(e) => setAmounts({ ...amounts, [g.id]: e.target.value })} />
            <button className={input} disabled={!(value > 0)} onClick={() => move(1)}>Add money</button>
            <button className={input} disabled={!(value > 0)} onClick={() => move(-1)}>Take out</button>
          </div>
        );
      })}
    </div>
  );
}
