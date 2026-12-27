import { Banknote, CreditCard, Landmark, Smartphone, Wallet, type LucideIcon } from 'lucide-react';
import type { WalletDto } from '../../lib/api';

export const WALLET_TYPES: { value: WalletDto['type']; label: string; icon: LucideIcon }[] = [
  { value: 'CASH', label: 'Cash', icon: Banknote },
  { value: 'BANK', label: 'Bank account', icon: Landmark },
  { value: 'UPI', label: 'UPI wallet', icon: Smartphone },
  { value: 'CREDIT_CARD', label: 'Credit card', icon: CreditCard },
  { value: 'CUSTOM', label: 'Other', icon: Wallet },
];

export const walletTypeInfo = (type: WalletDto['type']) => WALLET_TYPES.find((t) => t.value === type) ?? WALLET_TYPES[4];
