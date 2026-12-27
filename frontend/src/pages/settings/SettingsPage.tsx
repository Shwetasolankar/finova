import { useAuth } from '../../lib/auth';
import { DangerZone } from './DangerZone';
import { LoginHistory } from './LoginHistory';
import { PasswordForm } from './PasswordForm';
import { ProfileForm } from './ProfileForm';

export function SettingsPage() {
  const { user } = useAuth();
  if (!user) return null;
  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <h1 className="text-2xl font-bold">Settings</h1>
      <ProfileForm key={user.id} user={user} />
      <PasswordForm />
      <LoginHistory timezone={user.timezone} />
      <DangerZone />
    </div>
  );
}
