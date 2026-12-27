import { useQuery, useQueryClient } from '@tanstack/react-query';
import { getData, type CategoryDto, type WalletDto } from './api';

/** All wallets including archived ones; pages filter as needed. */
export function useWallets() {
  return useQuery({ queryKey: ['wallets'], queryFn: () => getData<WalletDto[]>('/wallets?includeArchived=true'), retry: false });
}

export function useCategories() {
  return useQuery({ queryKey: ['categories'], queryFn: () => getData<CategoryDto[]>('/categories'), staleTime: 5 * 60_000, retry: false });
}

/** After any money change, everything that shows balances or transactions must reload. */
export function useRefreshMoney() {
  const qc = useQueryClient();
  return () => Promise.all(['wallets', 'transactions', 'dashboard'].map((k) => qc.invalidateQueries({ queryKey: [k] })));
}
