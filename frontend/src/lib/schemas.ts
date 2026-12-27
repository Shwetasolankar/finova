import { z } from 'zod';

/** Same rule as the backend: 8-72 characters with at least one letter and one number. */
export const passwordRule = z
  .string()
  .min(8, 'Use at least 8 characters.')
  .max(72, 'Use at most 72 characters.')
  .regex(/[A-Za-z]/, 'Include at least one letter.')
  .regex(/\d/, 'Include at least one number.');

export const loginSchema = z.object({
  email: z.string().trim().min(1, 'Email is required.').email('Enter a valid email address.'),
  password: z.string().min(1, 'Password is required.'),
});

export const registerSchema = z
  .object({
    fullName: z.string().trim().min(1, 'Full name is required.').max(120, 'Full name is too long.'),
    email: z.string().trim().min(1, 'Email is required.').email('Enter a valid email address.'),
    password: passwordRule,
    confirmPassword: z.string().min(1, 'Please repeat the password.'),
  })
  .refine((v) => v.password === v.confirmPassword, { path: ['confirmPassword'], message: 'Passwords do not match.' });

export const forgotSchema = z.object({
  email: z.string().trim().min(1, 'Email is required.').email('Enter a valid email address.'),
});

export const resetSchema = z
  .object({ newPassword: passwordRule, confirmPassword: z.string().min(1, 'Please repeat the password.') })
  .refine((v) => v.newPassword === v.confirmPassword, { path: ['confirmPassword'], message: 'Passwords do not match.' });

export type LoginForm = z.infer<typeof loginSchema>;
export type RegisterForm = z.infer<typeof registerSchema>;
export type ForgotForm = z.infer<typeof forgotSchema>;
export type ResetForm = z.infer<typeof resetSchema>;

export const profileSchema = z.object({
  fullName: z.string().trim().min(1, 'Full name is required.').max(120, 'Full name is too long.'),
  timezone: z.string().min(1, 'Choose a timezone.'),
  currency: z.string().regex(/^[A-Za-z]{3}$/, 'Choose a currency.'),
});

export const changePasswordSchema = z
  .object({
    currentPassword: z.string().min(1, 'Enter your current password.'),
    newPassword: passwordRule,
    confirmPassword: z.string().min(1, 'Please repeat the new password.'),
  })
  .refine((v) => v.newPassword === v.confirmPassword, { path: ['confirmPassword'], message: 'Passwords do not match.' })
  .refine((v) => v.newPassword !== v.currentPassword, { path: ['newPassword'], message: 'Choose a different password.' });

export type ProfileForm = z.infer<typeof profileSchema>;
export type ChangePasswordForm = z.infer<typeof changePasswordSchema>;

/** Money typed by the user: digits with at most 2 decimals. Kept as text until submit so nothing is rounded silently. */
export const moneyText = z.string().trim().regex(/^\d{1,15}(\.\d{1,2})?$/, 'Enter an amount such as 250 or 250.50.');
export const positiveMoney = moneyText.refine((v) => Number(v) > 0, 'Amount must be greater than zero.');
const optionalMoney = z.string().trim().regex(/^(\d{1,15}(\.\d{1,2})?)?$/, 'Enter an amount such as 250 or 250.50.');

export const walletSchema = z.object({
  name: z.string().trim().min(1, 'Wallet name is required.').max(80, 'Name is too long.'),
  type: z.enum(['CASH', 'BANK', 'UPI', 'CREDIT_CARD', 'CUSTOM']),
  initialBalance: optionalMoney,
  creditLimit: optionalMoney,
});
export type WalletForm = z.infer<typeof walletSchema>;

export const transactionSchema = z
  .object({
    type: z.enum(['INCOME', 'EXPENSE', 'TRANSFER']),
    walletId: z.string().min(1, 'Choose a wallet.'),
    toWalletId: z.string().optional(),
    categoryId: z.string().optional(),
    amount: positiveMoney,
    occurredAt: z.string().min(1, 'Choose a date and time.'),
    description: z.string().max(255, 'Description is too long.').optional(),
    merchant: z.string().max(120, 'Merchant is too long.').optional(),
    paymentMethod: z.string().max(30).optional(),
    notes: z.string().max(2000, 'Notes are too long.').optional(),
  })
  .superRefine((v, ctx) => {
    if (v.type !== 'TRANSFER') return;
    if (!v.toWalletId) ctx.addIssue({ code: 'custom', path: ['toWalletId'], message: 'Choose the receiving wallet.' });
    else if (v.toWalletId === v.walletId) ctx.addIssue({ code: 'custom', path: ['toWalletId'], message: 'Choose two different wallets.' });
  });
export type TransactionForm = z.infer<typeof transactionSchema>;
