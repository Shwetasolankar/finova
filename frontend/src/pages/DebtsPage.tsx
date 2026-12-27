import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { deleteData, errorMessage, getData, postData } from '../lib/api';

interface Debt { id: number; direction: string; name: string; principal: number; outstanding: number; emi: number; nextDue: string | null }
interface Sub { id: number; name: string; amount: number; cycle: string; nextDate: string }
const input = 'rounded border bg-transparent p-2';

function useRun() {
  const qc = useQueryClient();
  const [error, setError] = useState('');
  async function run(action: () => Promise<unknown>) {
    setError('');
    try {
      await action();
      await Promise.all(['debts', 'subscriptions', 'dashboard'].map((k) => qc.invalidateQueries({ queryKey: [k] })));
    } catch (e) {
      setError(errorMessage(e));
    }
  }
  return { error, run };
}

export function DebtsPage() {
  const { error, run } = useRun();
  const debts = useQuery({ queryKey: ['debts'], queryFn: () => getData<Debt[]>('/debts') });
  const [f, setF] = useState({ direction: 'BORROWED', name: '', principal: '', rate: '0', months: '', startDate: '' });
  const set = (k: keyof typeof f) => (e: { target: { value: string } }) => setF({ ...f, [k]: e.target.value });
  const ready = f.name.trim() && Number(f.principal) >= 1 && f.rate !== '' && Number(f.months) >= 1 && f.startDate;

  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-semibold">Debts &amp; EMI</h1>
      <p>Records only. Wallet balances do not change.</p>
      {error && <p role="alert" className="text-red-500">{error}</p>}
      <div className="flex flex-wrap gap-2">
        <select aria-label="Type" className={input} value={f.direction} onChange={set('direction')}>
          <option value="BORROWED">I borrowed</option>
          <option value="LENT">I lent</option>
        </select>
        <input aria-label="Person or bank" className={input} placeholder="Person or bank" value={f.name} onChange={set('name')} />
        <input aria-label="Loan amount" className={input} type="number" placeholder="Loan amount" value={f.principal} onChange={set('principal')} />
        <label>Interest % per year <input className={input} type="number" value={f.rate} onChange={set('rate')} /></label>
        <input aria-label="Months" className={input} type="number" placeholder="Months" value={f.months} onChange={set('months')} />
        <label>Start date <input className={input} type="date" value={f.startDate} onChange={set('startDate')} /></label>
        <button className={input} disabled={!ready} onClick={() => run(async () => {
          await postData('/debts', { ...f, principal: Number(f.principal), rate: Number(f.rate), months: Number(f.months) });
          setF({ ...f, name: '', principal: '', months: '' });
        })}>Add loan</button>
      </div>
      {debts.isError && <p role="alert">{errorMessage(debts.error)}</p>}
      {debts.data?.map((d) => (
        <div key={d.id} className="rounded border p-3">
          <p>{d.direction === 'LENT' ? 'Lent to' : 'Borrowed from'} {d.name}: {d.principal}</p>
          <p>EMI {d.emi} · Remaining principal {d.outstanding} · {d.nextDue ? `Next due ${d.nextDue}` : 'Fully paid'}</p>
          {d.nextDue && <button className={input} onClick={() => window.confirm('Mark the next EMI as paid?') && run(() => postData(`/debts/${d.id}/pay`, {}))}>Mark EMI paid</button>}
          <button className={input} onClick={() => window.confirm('Delete this loan?') && run(() => deleteData(`/debts/${d.id}`))}>Delete</button>
        </div>
      ))}
    </div>
  );
}

export function SubscriptionsPage() {
  const { error, run } = useRun();
  const subs = useQuery({ queryKey: ['subscriptions'], queryFn: () => getData<Sub[]>('/subscriptions') });
  const [f, setF] = useState({ name: '', amount: '', cycle: 'MONTHLY', nextDate: '' });
  const set = (k: keyof typeof f) => (e: { target: { value: string } }) => setF({ ...f, [k]: e.target.value });
  const monthly = (subs.data ?? []).reduce((t, s) => t + s.amount * (s.cycle === 'WEEKLY' ? 52 / 12 : s.cycle === 'YEARLY' ? 1 / 12 : 1), 0);

  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-semibold">Subscriptions</h1>
      <p>About {monthly.toFixed(2)} per month</p>
      {error && <p role="alert" className="text-red-500">{error}</p>}
      <div className="flex flex-wrap gap-2">
        <input aria-label="Name" className={input} placeholder="Name" value={f.name} onChange={set('name')} />
        <input aria-label="Amount" className={input} type="number" placeholder="Amount" value={f.amount} onChange={set('amount')} />
        <select aria-label="Cycle" className={input} value={f.cycle} onChange={set('cycle')}>
          <option value="WEEKLY">Weekly</option>
          <option value="MONTHLY">Monthly</option>
          <option value="YEARLY">Yearly</option>
        </select>
        <label>Next renewal <input className={input} type="date" value={f.nextDate} onChange={set('nextDate')} /></label>
        <button className={input} disabled={!f.name.trim() || !(Number(f.amount) > 0) || !f.nextDate} onClick={() => run(async () => {
          await postData('/subscriptions', { ...f, amount: Number(f.amount) });
          setF({ ...f, name: '', amount: '' });
        })}>Add subscription</button>
      </div>
      {subs.isError && <p role="alert">{errorMessage(subs.error)}</p>}
      {subs.data?.map((s) => (
        <div key={s.id} className="rounded border p-3">
          <p>{s.name}: {s.amount} ({s.cycle.toLowerCase()}) · Next {s.nextDate}</p>
          <button className={input} onClick={() => run(() => postData(`/subscriptions/${s.id}/renew`, {}))}>Renewed</button>
          <button className={input} onClick={() => window.confirm('Cancel this subscription?') && run(() => deleteData(`/subscriptions/${s.id}`))}>Cancel</button>
        </div>
      ))}
    </div>
  );
}
