import { zodResolver } from '@hookform/resolvers/zod';
import { useForm } from 'react-hook-form';
import { Button } from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import { Field } from '../../components/ui/Field';
import { useToast } from '../../components/ui/Toast';
import { errorMessage, postData } from '../../lib/api';
import { useAuth } from '../../lib/auth';
import { changePasswordSchema, type ChangePasswordForm } from '../../lib/schemas';

export function PasswordForm() {
  const { logout } = useAuth();
  const toast = useToast();
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } =
    useForm<ChangePasswordForm>({ resolver: zodResolver(changePasswordSchema) });

  const onSubmit = handleSubmit(async ({ currentPassword, newPassword }) => {
    try {
      await postData('/users/me/password', { currentPassword, newPassword });
      reset();
      toast.success('Password changed. Please log in again.');
      await logout(); // the server ended all sessions
    } catch (err) {
      toast.error(errorMessage(err));
    }
  });

  return (
    <Card>
      <h2 className="text-lg font-semibold">Change password</h2>
      <p className="mb-4 text-sm text-muted">You will be logged out on all devices after changing it.</p>
      <form onSubmit={onSubmit} noValidate className="grid max-w-md gap-4">
        <Field label="Current password" type="password" autoComplete="current-password" error={errors.currentPassword?.message} {...register('currentPassword')} />
        <Field label="New password" type="password" autoComplete="new-password" error={errors.newPassword?.message} {...register('newPassword')} />
        <Field label="Confirm new password" type="password" autoComplete="new-password" error={errors.confirmPassword?.message} {...register('confirmPassword')} />
        <div><Button type="submit" loading={isSubmitting}>Change password</Button></div>
      </form>
    </Card>
  );
}
