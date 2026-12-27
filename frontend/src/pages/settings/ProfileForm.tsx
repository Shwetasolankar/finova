import { zodResolver } from '@hookform/resolvers/zod';
import { useMemo } from 'react';
import { useForm } from 'react-hook-form';
import { Button } from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import { Field } from '../../components/ui/Field';
import { SelectField } from '../../components/ui/SelectField';
import { useToast } from '../../components/ui/Toast';
import { errorMessage, patchData, type UserDto } from '../../lib/api';
import { useAuth } from '../../lib/auth';
import { profileSchema, type ProfileForm as ProfileValues } from '../../lib/schemas';

const CURRENCIES = ['INR', 'USD', 'EUR', 'GBP', 'AED', 'SGD', 'AUD', 'CAD', 'JPY'];
const FALLBACK_ZONES = ['Asia/Kolkata', 'UTC', 'Europe/London', 'America/New_York', 'Asia/Dubai', 'Asia/Singapore', 'Australia/Sydney'];

function timezoneList(current: string): string[] {
  const all = typeof Intl.supportedValuesOf === 'function' ? Intl.supportedValuesOf('timeZone') : FALLBACK_ZONES;
  return all.includes(current) ? all : [current, ...all];
}

export function ProfileForm({ user }: { user: UserDto }) {
  const { updateUser } = useAuth();
  const toast = useToast();
  const zones = useMemo(() => timezoneList(user.timezone), [user.timezone]);
  const currencies = CURRENCIES.includes(user.currency) ? CURRENCIES : [user.currency, ...CURRENCIES];

  const { register, handleSubmit, formState: { errors, isSubmitting, isDirty } } = useForm<ProfileValues>({
    resolver: zodResolver(profileSchema),
    defaultValues: { fullName: user.fullName, timezone: user.timezone, currency: user.currency },
  });

  const onSubmit = handleSubmit(async (values) => {
    try {
      const updated = await patchData<UserDto>('/users/me', values);
      updateUser(updated);
      toast.success('Profile saved.');
    } catch (err) {
      toast.error(errorMessage(err));
    }
  });

  return (
    <Card>
      <h2 className="text-lg font-semibold">Profile</h2>
      <p className="mb-4 text-sm text-muted">Signed in as {user.email}. Your timezone decides where each month starts and ends.</p>
      <form onSubmit={onSubmit} noValidate className="grid gap-4 sm:grid-cols-2">
        <div className="sm:col-span-2"><Field label="Full name" error={errors.fullName?.message} {...register('fullName')} /></div>
        <SelectField label="Timezone" error={errors.timezone?.message} options={zones.map((z) => ({ value: z, label: z }))} {...register('timezone')} />
        <SelectField label="Currency" error={errors.currency?.message} options={currencies.map((c) => ({ value: c, label: c }))} {...register('currency')} />
        <div className="sm:col-span-2"><Button type="submit" loading={isSubmitting} disabled={!isDirty}>Save changes</Button></div>
      </form>
    </Card>
  );
}
