import { useState } from 'react';
import { Button } from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import { ConfirmDialog } from '../../components/ui/ConfirmDialog';
import { Field } from '../../components/ui/Field';
import { useToast } from '../../components/ui/Toast';
import { errorMessage, postData } from '../../lib/api';
import { useAuth } from '../../lib/auth';

type Action = 'deactivate' | 'delete' | null;

const TEXT = {
  deactivate: {
    title: 'Deactivate your account?',
    description: 'You will be logged out and will not be able to log in again until an administrator re-activates the account. Your data is kept.',
    confirm: 'Deactivate account',
    url: '/users/me/deactivate',
    done: 'Account deactivated.',
  },
  delete: {
    title: 'Delete your account permanently?',
    description: 'All your wallets, transactions, budgets and goals will be erased. This cannot be undone.',
    confirm: 'Delete forever',
    url: '/users/me/delete',
    done: 'Account deleted.',
  },
} as const;

export function DangerZone() {
  const { logout } = useAuth();
  const toast = useToast();
  const [action, setAction] = useState<Action>(null);
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const close = () => { setAction(null); setPassword(''); setError(null); };

  const confirm = async () => {
    if (!action) return;
    if (!password) { setError('Enter your password to continue.'); return; }
    setBusy(true);
    setError(null);
    try {
      await postData(TEXT[action].url, { password });
      toast.success(TEXT[action].done);
      close();
      await logout();
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Card className="border-danger/40">
      <h2 className="text-lg font-semibold text-danger">Danger zone</h2>
      <p className="mb-4 text-sm text-muted">These actions ask for your password.</p>
      <div className="flex flex-wrap gap-3">
        <Button variant="secondary" onClick={() => setAction('deactivate')}>Deactivate account</Button>
        <Button variant="danger" onClick={() => setAction('delete')}>Delete account</Button>
      </div>
      <ConfirmDialog
        open={action !== null}
        title={action ? TEXT[action].title : ''}
        description={action ? TEXT[action].description : ''}
        confirmLabel={action ? TEXT[action].confirm : ''}
        danger
        loading={busy}
        onConfirm={() => void confirm()}
        onCancel={close}
      >
        <Field label="Your password" type="password" autoComplete="current-password" value={password}
          onChange={(e) => setPassword(e.target.value)} error={error ?? undefined} />
      </ConfirmDialog>
    </Card>
  );
}
