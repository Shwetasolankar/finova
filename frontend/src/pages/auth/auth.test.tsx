import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { App } from '../../App';
import { fakeAuth, renderWithAuth } from '../../test/renderWithAuth';

describe('Login page', () => {
  it('shows validation errors when submitted empty', async () => {
    const auth = fakeAuth({ status: 'anonymous', user: null });
    renderWithAuth(<App />, auth, '/login');
    await userEvent.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByText('Email is required.')).toBeInTheDocument();
    expect(screen.getByText('Password is required.')).toBeInTheDocument();
    expect(auth.login).not.toHaveBeenCalled();
  });

  it('rejects an invalid email before calling the server', async () => {
    const auth = fakeAuth({ status: 'anonymous', user: null });
    renderWithAuth(<App />, auth, '/login');
    await userEvent.type(screen.getByLabelText('Email'), 'not-an-email');
    await userEvent.type(screen.getByLabelText('Password'), 'Secret123');
    await userEvent.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByText('Enter a valid email address.')).toBeInTheDocument();
    expect(auth.login).not.toHaveBeenCalled();
  });

  it('calls login with the entered values', async () => {
    const auth = fakeAuth({ status: 'anonymous', user: null });
    renderWithAuth(<App />, auth, '/login');
    await userEvent.type(screen.getByLabelText('Email'), 'asha@example.com');
    await userEvent.type(screen.getByLabelText('Password'), 'Secret123');
    await userEvent.click(screen.getByRole('button', { name: 'Log in' }));
    await waitFor(() => expect(auth.login).toHaveBeenCalledWith('asha@example.com', 'Secret123'));
  });

  it('shows the server error when login fails', async () => {
    const auth = fakeAuth({ status: 'anonymous', user: null, login: vi.fn().mockRejectedValue(new Error('Invalid email or password.')) });
    renderWithAuth(<App />, auth, '/login');
    await userEvent.type(screen.getByLabelText('Email'), 'asha@example.com');
    await userEvent.type(screen.getByLabelText('Password'), 'WrongPass1');
    await userEvent.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password.');
  });
});

describe('Register page', () => {
  const anon = () => fakeAuth({ status: 'anonymous', user: null });

  it('requires matching passwords', async () => {
    const auth = anon();
    renderWithAuth(<App />, auth, '/register');
    await userEvent.type(screen.getByLabelText('Full name'), 'Asha Patil');
    await userEvent.type(screen.getByLabelText('Email'), 'asha@example.com');
    await userEvent.type(screen.getByLabelText('Password'), 'Secret123');
    await userEvent.type(screen.getByLabelText('Confirm password'), 'Secret124');
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText('Passwords do not match.')).toBeInTheDocument();
    expect(auth.register).not.toHaveBeenCalled();
  });

  it('rejects a password without a number', async () => {
    renderWithAuth(<App />, anon(), '/register');
    await userEvent.type(screen.getByLabelText('Password'), 'onlyletters');
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText('Include at least one number.')).toBeInTheDocument();
  });

  it('submits valid details and shows the success screen', async () => {
    const auth = anon();
    renderWithAuth(<App />, auth, '/register');
    await userEvent.type(screen.getByLabelText('Full name'), 'Asha Patil');
    await userEvent.type(screen.getByLabelText('Email'), 'asha@example.com');
    await userEvent.type(screen.getByLabelText('Password'), 'Secret123');
    await userEvent.type(screen.getByLabelText('Confirm password'), 'Secret123');
    await userEvent.click(screen.getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText('Account created')).toBeInTheDocument();
    expect(auth.register).toHaveBeenCalledWith({ fullName: 'Asha Patil', email: 'asha@example.com', password: 'Secret123' });
  });
});

describe('Protected routes', () => {
  it('sends logged-out visitors to the login page', async () => {
    renderWithAuth(<App />, fakeAuth({ status: 'anonymous', user: null }), '/wallets');
    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument();
  });

  it('shows a loading state while the session is being restored', () => {
    renderWithAuth(<App />, fakeAuth({ status: 'loading', user: null }), '/');
    expect(screen.getByRole('status', { name: 'Loading' })).toBeInTheDocument();
  });
});
