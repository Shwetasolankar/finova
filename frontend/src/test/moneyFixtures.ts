import type { CategoryDto, PageDto, TransactionDto, WalletDto } from '../lib/api';

export const cash: WalletDto = { id: 1, name: 'Cash', type: 'CASH', currency: 'INR', balance: 1000, creditLimit: null, archived: false };
export const bank: WalletDto = { id: 2, name: 'Bank', type: 'BANK', currency: 'INR', balance: 5000.5, creditLimit: null, archived: false };
export const card: WalletDto = { id: 3, name: 'HDFC Card', type: 'CREDIT_CARD', currency: 'INR', balance: -1200, creditLimit: 50000, archived: false };

export const categories: CategoryDto[] = [
  { id: 1, name: 'Food & Dining', kind: 'EXPENSE', icon: 'utensils', color: '#F97316', isDefault: true },
  { id: 2, name: 'Salary', kind: 'INCOME', icon: 'briefcase', color: '#19C2B0', isDefault: true },
];

const base = { toWalletId: null, toWalletName: null, categoryId: null, categoryName: null, categoryColor: null, merchant: null, paymentMethod: null, notes: null, createdAt: '2026-12-10T07:00:00Z' };
export const expense: TransactionDto = { ...base, id: 5, type: 'EXPENSE', walletId: 1, walletName: 'Cash', amount: 250.5, description: 'Lunch', categoryId: 1, categoryName: 'Food & Dining', categoryColor: '#F97316', occurredAt: '2026-12-10T07:00:00Z' };
export const transfer: TransactionDto = { ...base, id: 6, type: 'TRANSFER', walletId: 1, walletName: 'Cash', toWalletId: 2, toWalletName: 'Bank', amount: 300, description: 'Move money', occurredAt: '2026-12-11T07:00:00Z' };
export const opening: TransactionDto = { ...base, id: 7, type: 'OPENING', walletId: 1, walletName: 'Cash', amount: 1000, description: 'Opening balance', occurredAt: '2026-12-01T07:00:00Z' };

export const pageOf = (content: TransactionDto[], extra: Partial<PageDto<TransactionDto>> = {}): PageDto<TransactionDto> =>
  ({ content, page: 0, size: 10, totalElements: content.length, totalPages: 1, ...extra });
