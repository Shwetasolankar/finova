import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import * as api from '../../lib/api';
import { fakeAuth, renderWithAuth, testUser } from '../../test/renderWithAuth';
import { SettingsPage } from './SettingsPage';

const emptyHistory = { content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 };

describe('Settings', () => {
  beforeEach(() => { vi.spyOn(api, 'getData').mockResolvedValue(emptyHistory); });
  afterEach(() => vi.restoreAllMocks());

  it('saves the profile and updates the logged-in user', async () => {
    const updated = { ...testUser, fullName: 'Asha P' };
    const patch = vi.spyOn(api, 'patchData').mockResolvedValue(updated);
    const auth = fakeAuth();
    renderWithAuth(<SettingsPage />, auth);

    const name = screen.getByLabelText('Full name');
    await userEvent.clear(name);
    await userEvent.type(name, 'Asha P');
    await userEvent.click(screen.getByRole('button', { name: 'Save changes' }));

    await waitFor(() => expect(patch).toHaveBeenCalledWith('/users/me', { fullName: 'Asha P', timezone: 'Asia/Kolkata', currency: 'INR' }));
    expect(auth.updateUser).toHaveBeenCalledWith(updated);
    expect(await screen.findByText('Profile saved.')).toBeInTheDocument();
  });

  it('does not save an empty name', async () => {
    const patch = vi.spyOn(api, 'patchData');
    renderWithAuth(<SettingsPage />);
    const name = screen.getByLabelText('Full name');
    await userEvent.clear(name);
    await userEvent.click(screen.getByRole('button', { name: 'Save changes' }));
    expect(await screen.findByText('Full name is required.')).toBeInTheDocument();
    expect(patch).not.toHaveBeenCalled();
  });

  it('checks the new password before sending', async () => {
    const post = vi.spyOn(api, 'postData');
    renderWithAuth(<SettingsPage />);
    await userEvent.type(screen.getByLabelText('Current password'), 'Secret123');
    await userEvent.type(screen.getByLabelText('New password'), 'Secret123');
    await userEvent.type(screen.getByLabelText('Confirm new password'), 'Secret123');
    await userEvent.click(screen.getByRole('button', { name: 'Change password' }));
    expect(await screen.findByText('Choose a different password.')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it('changes the password and logs out', async () => {
    const post = vi.spyOn(api, 'postData').mockResolvedValue(null as never);
    const auth = fakeAuth();
    renderWithAuth(<SettingsPage />, auth);
    await userEvent.type(screen.getByLabelText('Current password'), 'Secret123');
    await userEvent.type(screen.getByLabelText('New password'), 'NewSecret456');
    await userEvent.type(screen.getByLabelText('Confirm new password'), 'NewSecret456');
    await userEvent.click(screen.getByRole('button', { name: 'Change password' }));
    await waitFor(() => expect(post).toHaveBeenCalledWith('/users/me/password', { currentPassword: 'Secret123', newPassword: 'NewSecret456' }));
    await waitFor(() => expect(auth.logout).toHaveBeenCalled());
  });

  it('lists login history with success and failed attempts', async () => {
    vi.spyOn(api, 'getData').mockResolvedValue({
      content: [
        { success: true, failureReason: null, ipAddress: '127.0.0.1', userAgent: 'Mozilla/5.0 Chrome/120.0 Safari/537.36', createdAt: '2026-12-15T07:00:00Z' },
        { success: false, failureReason: 'BAD_CREDENTIALS', ipAddress: '10.0.0.2', userAgent: null, createdAt: '2026-12-14T07:00:00Z' },
      ],
      page: 0, size: 10, totalElements: 2, totalPages: 1,
    });
    renderWithAuth(<SettingsPage />);
    expect(await screen.findByText('Success')).toBeInTheDocument();
    expect(screen.getByText('Failed: Wrong email or password')).toBeInTheDocument();
    expect(screen.getByText('Chrome')).toBeInTheDocument();
  });

  it('asks for the password before deleting the account', async () => {
    const post = vi.spyOn(api, 'postData').mockResolvedValue(null as never);
    const auth = fakeAuth();
    renderWithAuth(<SettingsPage />, auth);

    await userEvent.click(screen.getByRole('button', { name: 'Delete account' }));
    const dialog = screen.getByRole('dialog');
    await userEvent.click(screen.getByRole('button', { name: 'Delete forever' }));
    expect(screen.getByText('Enter your password to continue.')).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();

    await userEvent.type(screen.getByLabelText('Your password'), 'Secret123');
    await userEvent.click(screen.getByRole('button', { name: 'Delete forever' }));
    await waitFor(() => expect(post).toHaveBeenCalledWith('/users/me/delete', { password: 'Secret123' }));
    await waitFor(() => expect(auth.logout).toHaveBeenCalled());
    expect(dialog).not.toBeInTheDocument();
  });

  it('shows the server message when the password is wrong and keeps the user logged in', async () => {
    vi.spyOn(api, 'postData').mockRejectedValue(new Error('The password you entered is incorrect.'));
    const auth = fakeAuth();
    renderWithAuth(<SettingsPage />, auth);
    await userEvent.click(screen.getByRole('button', { name: 'Deactivate account' }));
    await userEvent.type(screen.getByLabelText('Your password'), 'bad');
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Deactivate account' }));
    expect(await screen.findByText('The password you entered is incorrect.')).toBeInTheDocument();
    expect(auth.logout).not.toHaveBeenCalled();
  });

  it('closes the dialog with Cancel', async () => {
    renderWithAuth(<SettingsPage />);
    await userEvent.click(screen.getByRole('button', { name: 'Delete account' }));
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });
});
