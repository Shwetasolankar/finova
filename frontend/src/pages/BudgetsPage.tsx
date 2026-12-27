import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { deleteData, errorMessage, getData, postData } from '../lib/api';
import { useCategories } from '../lib/queries';

interface Budget { id: number; categoryName: string | null; period: string; amount: number; spent: number; percent: number }

const input = 'rounded border bg-transparent p-2';

export function BudgetsPage() {
  const qc = useQueryClient();
  const budgets = useQuery({ queryKey: ['budgets'], queryFn: () => getData<Budget[]>('/budgets'), refetchOnMount: 'always' });
  const categories = useCategories();
  const [categoryId, setCategoryId] = useState('');
  const [period, setPeriod] = useState('MONTHLY');
  const [amount, setAmount] = useState('');
  const [name, setName] = useState('');
  const [error, setError] = useState('');

  async function run(action: () => Promise<unknown>) {
    setError('');
    try {
      await action();
      await Promise.all(['budgets', 'categories'].map((k) => qc.invalidateQueries({ queryKey: [k] })));
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-semibold">Budgets</h1>
      {error && <p role="alert" className="text-red-500">{error}</p>}

      <div className="flex flex-wrap gap-2">
        <select aria-label="Category" className={input} value={categoryId} onChange={(e) => setCategoryId(e.target.value)}>
          <option value="">All expenses</option>
          {categories.data?.filter((c) => c.kind === 'EXPENSE').map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
        </select>
        <select aria-label="Period" className={input} value={period} onChange={(e) => setPeriod(e.target.value)}>
          <option value="WEEKLY">Weekly</option>
          <option value="MONTHLY">Monthly</option>
          <option value="YEARLY">Yearly</option>
        </select>
        <input aria-label="Amount" className={input} type="number" min="1" placeholder="Amount" value={amount} onChange={(e) => setAmount(e.target.value)} />
        <button className={input} disabled={!(Number(amount) > 0)} onClick={() => run(async () => {
          await postData('/budgets', { categoryId: categoryId ? Number(categoryId) : null, period, amount: Number(amount) });
          setAmount('');
        })}>Add budget</button>
      </div>

      <div className="flex flex-wrap gap-2">
        <input aria-label="New category" className={input} maxLength={60} placeholder="New expense category" value={name} onChange={(e) => setName(e.target.value)} />
        <button className={input} disabled={!name.trim()} onClick={() => run(async () => {
          await postData('/categories', { name, kind: 'EXPENSE' });
          setName('');
        })}>Add category</button>
      </div>

      {budgets.isLoading && <p>Loading…</p>}
      {budgets.isError && <p role="alert">{errorMessage(budgets.error)}</p>}
      {budgets.data?.length === 0 && <p>No budgets yet.</p>}
      {budgets.data?.map((b) => (
        <div key={b.id} className="rounded border p-3">
          <div className="flex justify-between">
            <span>{b.categoryName ?? 'All expenses'} ({b.period.toLowerCase()})</span>
            <button onClick={() => window.confirm('Delete this budget?') && run(() => deleteData(`/budgets/${b.id}`))}>Delete</button>
          </div>
          <progress style={{ accentColor: b.percent >= 100 ? "red" : b.percent >= 75 ? "orange" : "green" }} className="w-full" max={100} value={Math.min(b.percent, 100)} />
          <p className={b.percent >= 100 ? 'text-red-500' : b.percent >= 75 ? 'text-amber-500' : ''}>
            {b.spent} / {b.amount} ({b.percent}%){b.percent >= 100 ? ' · Limit reached' : b.percent >= 75 ? ' · Close to limit' : ''}
          </p>
        </div>
      ))}
    </div>
  );
}
