import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { errorMessage, getData, postData } from '../lib/api';

interface Detail {
  me: number;
  members: { id: number; name: string; balance: number }[];
  expenses: { description: string; amount: number; paidBy: string; date: string }[];
  suggestions: { fromId: number; from: string; toId: number; to: string; amount: number }[];
}
const input = 'rounded border bg-transparent p-2';

export function GroupsPage() {
  const qc = useQueryClient();
  const [groupId, setGroupId] = useState<number | null>(null);
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [description, setDescription] = useState('');
  const [amount, setAmount] = useState('');
  const [error, setError] = useState('');
  const groups = useQuery({ queryKey: ['groups'], queryFn: () => getData<{ id: number; name: string }[]>('/groups') });
  const detail = useQuery({ queryKey: ['groups', groupId], enabled: groupId !== null, queryFn: () => getData<Detail>(`/groups/${groupId}`) });

  async function run(action: () => Promise<unknown>) {
    setError('');
    try {
      await action();
      await qc.invalidateQueries({ queryKey: ['groups'] });
    } catch (e) {
      setError(errorMessage(e));
    }
  }
  const d = detail.data;

  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-semibold">Shared expenses</h1>
      {error && <p role="alert" className="text-red-500">{error}</p>}
      <div className="flex flex-wrap gap-2">
        <input aria-label="Group name" className={input} placeholder="New group name" value={name} onChange={(e) => setName(e.target.value)} />
        <button className={input} disabled={!name.trim()} onClick={() => run(async () => { await postData('/groups', { name }); setName(''); })}>Create group</button>
      </div>
      <div className="flex flex-wrap gap-2">
        {groups.data?.map((g) => <button key={g.id} className={`${input} ${g.id === groupId ? 'font-bold' : ''}`} onClick={() => setGroupId(g.id)}>{g.name}</button>)}
      </div>
      {d && (
        <div className="space-y-3 rounded border p-3">
          <div className="flex flex-wrap gap-2">
            <input aria-label="Member email" className={input} placeholder="Member's email" value={email} onChange={(e) => setEmail(e.target.value)} />
            <button className={input} disabled={!email.trim()} onClick={() => run(async () => { await postData(`/groups/${groupId}/members`, { email }); setEmail(''); })}>Add member</button>
          </div>
          <div className="flex flex-wrap gap-2">
            <input aria-label="Description" className={input} placeholder="What was it for?" value={description} onChange={(e) => setDescription(e.target.value)} />
            <input aria-label="Amount" className={input} type="number" placeholder="Amount you paid" value={amount} onChange={(e) => setAmount(e.target.value)} />
            <button className={input} disabled={!description.trim() || !(Number(amount) > 0)} onClick={() => run(async () => {
              await postData(`/groups/${groupId}/expenses`, { description, amount: Number(amount) });
              setDescription(''); setAmount('');
            })}>Add shared expense</button>
          </div>
          <h2 className="font-semibold">Balances</h2>
          {d.members.map((m) => <p key={m.id}>{m.name}: {m.balance > 0 ? `gets back ${m.balance}` : m.balance < 0 ? `owes ${-m.balance}` : 'settled'}</p>)}
          {d.suggestions.map((s) => (
            <p key={`${s.fromId}-${s.toId}`}>
              {s.from} pays {s.to} {s.amount}{' '}
              {(s.fromId === d.me || s.toId === d.me) && (
                <button className={input} onClick={() => window.confirm('Record this payment as done?') && run(() => postData(`/groups/${groupId}/settlements`, { fromId: s.fromId, toId: s.toId, amount: s.amount }))}>Mark paid</button>
              )}
            </p>
          ))}
          <h2 className="font-semibold">Expenses</h2>
          {d.expenses.map((e, i) => <p key={i}>{e.date}: {e.description}, {e.amount} (paid by {e.paidBy})</p>)}
        </div>
      )}
    </div>
  );
}
