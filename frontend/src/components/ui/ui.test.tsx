import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Wallet } from 'lucide-react';
import { Button } from './Button';
import { EmptyState } from './EmptyState';
import { ErrorState } from './ErrorState';

describe('Button', () => {
  it('calls onClick', async () => {
    const onClick = vi.fn();
    render(<Button onClick={onClick}>Save changes</Button>);
    await userEvent.click(screen.getByRole('button', { name: 'Save changes' }));
    expect(onClick).toHaveBeenCalledTimes(1);
  });

  it('is disabled and busy while loading', () => {
    render(<Button loading>Save changes</Button>);
    const btn = screen.getByRole('button', { name: 'Save changes' });
    expect(btn).toBeDisabled();
    expect(btn).toHaveAttribute('aria-busy', 'true');
  });
});

describe('EmptyState', () => {
  it('shows title and description', () => {
    render(<EmptyState icon={Wallet} title="No wallets yet" description="Add your first wallet." />);
    expect(screen.getByRole('heading', { name: 'No wallets yet' })).toBeInTheDocument();
    expect(screen.getByText('Add your first wallet.')).toBeInTheDocument();
  });
});

describe('ErrorState', () => {
  it('announces the error and offers retry', async () => {
    const retry = vi.fn();
    render(<ErrorState message="Cannot reach the FINOVA server." onRetry={retry} />);
    expect(screen.getByRole('alert')).toHaveTextContent('Cannot reach the FINOVA server.');
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(retry).toHaveBeenCalled();
  });
});
