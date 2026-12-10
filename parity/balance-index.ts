/**
 * The one balance engine for the unified app.
 *
 * Every function is pure: it reads plain objects and returns numbers or new
 * arrays/objects. No Supabase imports, no network calls, no mutation of inputs.
 *
 * Sign conventions (locked by the product decisions):
 *  - Ledger entries: `amount` is positive; `direction: "in"` adds, `"out"` subtracts.
 *  - Contact balance: positive means the contact owes you ("you will get").
 *  - Group net: positive means others owe that member; a settlement from a
 *    debtor increases their net, a settlement to a creditor decreases it.
 *  - Currency codes are opaque: nothing here converts or nets across them.
 */

import type {
  BalanceInput,
  DisplayConversion,
  LedgerEntry,
  RateSnapshot,
  RateSnapshots,
  Settlement,
  SimplifiedDebt,
  SplitExpense,
  SplitShare,
} from "./types";

/** Amounts at or below one cent are not worth suggesting as a settlement. */
const SETTLEMENT_THRESHOLD = 0.01;

function isLive(row: { deleted_at?: string | null }): boolean {
  return row.deleted_at === undefined || row.deleted_at === null;
}

/** Canonical sign convention: 'in' is positive, 'out' is negative. */
export function signedAmount(entry: Pick<LedgerEntry, "amount" | "direction">): number {
  return entry.direction === "in" ? entry.amount : -entry.amount;
}

function roundMoney(amount: number): number {
  return Math.round(amount * 100) / 100;
}

/** Sum of in minus out for one account, ignoring soft-deleted entries. */
export function computeAccountBalance(
  entries: readonly LedgerEntry[],
  accountId: string,
  openingBalance = 0,
): number {
  let balance = openingBalance;
  for (const entry of entries) {
    if (entry.account_id === accountId && isLive(entry)) {
      balance += signedAmount(entry);
    }
  }
  return balance;
}

/**
 * Khatabook balance for one contact: Σ(in − out), ignoring soft-deleted rows.
 * A positive result means they owe you ("you will get").
 */
export function computeContactBalance(
  entries: readonly LedgerEntry[],
  contactId: string,
): number {
  let balance = 0;
  for (const entry of entries) {
    if (entry.contact_id === contactId && isLive(entry)) {
      balance += signedAmount(entry);
    }
  }
  return balance;
}

/**
 * Resolve the single currency a net can be expressed in. When the caller does
 * not specify one, a lone currency can be inferred; silently combining two
 * currencies is never allowed.
 */
function resolveCurrency(
  expenses: readonly SplitExpense[],
  shares: readonly SplitShare[],
  settlements: readonly Settlement[],
  explicitCurrency?: string,
): string | null {
  if (explicitCurrency !== undefined) return explicitCurrency;

  const currencies = new Set<string>();
  for (const expense of expenses) {
    if (isLive(expense)) currencies.add(expense.currency);
  }
  for (const share of shares) currencies.add(share.currency);
  for (const settlement of settlements) currencies.add(settlement.currency);

  if (currencies.size === 0) return null;
  if (currencies.size > 1) {
    throw new Error(
      `computeSplitNet cannot net multiple currencies (${[...currencies].sort().join(", ")}); pass an explicit currency`,
    );
  }
  return [...currencies][0] ?? null;
}

/**
 * Per-currency group net for one member: paid amount minus share amount, then
 * adjusted by settlements. Positive means others owe this member.
 *
 * Shares carry the persisted amounts for all four split rules (equal, exact,
 * shares, percent), so no split-rule arithmetic is duplicated here.
 */
export function computeSplitNet(
  expenses: readonly SplitExpense[],
  shares: readonly SplitShare[],
  settlements: readonly Settlement[],
  memberId: string,
  currency?: string,
): number {
  const targetCurrency = resolveCurrency(expenses, shares, settlements, currency);
  if (targetCurrency === null) return 0;

  const deletedExpenseIds = new Set(
    expenses.filter((expense) => !isLive(expense)).map((expense) => expense.id),
  );

  let net = 0;
  for (const share of shares) {
    if (share.currency !== targetCurrency) continue;
    if (share.user_id !== memberId && share.contact_id !== memberId) continue;
    if (deletedExpenseIds.has(share.split_expense_id)) continue;
    net += (share.paid_amount ?? 0) - share.share_amount;
  }

  for (const settlement of settlements) {
    if (settlement.currency !== targetCurrency) continue;
    if (settlement.from_user_id === memberId) {
      net += settlement.amount;
    } else if (settlement.to_user_id === memberId) {
      net -= settlement.amount;
    }
  }

  return net;
}

/**
 * Greedy debt simplification, computed independently for each currency.
 * Accepts pairwise debts (`fromUserId` owes `toUserId`) or signed net balances
 * (`userId`, positive = owed to them). Suggestions only; never writes anything.
 */
export function simplifyDebts(balances: readonly BalanceInput[]): SimplifiedDebt[] {
  const netsByCurrency = new Map<string, Map<string, number>>();

  for (const balance of balances) {
    let nets = netsByCurrency.get(balance.currency);
    if (nets === undefined) {
      nets = new Map<string, number>();
      netsByCurrency.set(balance.currency, nets);
    }

    if ("userId" in balance) {
      nets.set(balance.userId, (nets.get(balance.userId) ?? 0) + balance.amount);
    } else {
      nets.set(
        balance.fromUserId,
        (nets.get(balance.fromUserId) ?? 0) - balance.amount,
      );
      nets.set(
        balance.toUserId,
        (nets.get(balance.toUserId) ?? 0) + balance.amount,
      );
    }
  }

  const suggestions: SimplifiedDebt[] = [];

  for (const currency of [...netsByCurrency.keys()].sort()) {
    const nets = netsByCurrency.get(currency);
    if (nets === undefined) continue;

    const debtors = [...nets.entries()]
      .filter(([, amount]) => amount < -SETTLEMENT_THRESHOLD)
      .map(([userId, amount]) => ({ userId, amount: roundMoney(-amount) }))
      .filter(({ amount }) => amount > SETTLEMENT_THRESHOLD)
      .sort((a, b) => b.amount - a.amount || a.userId.localeCompare(b.userId));

    const creditors = [...nets.entries()]
      .filter(([, amount]) => amount > SETTLEMENT_THRESHOLD)
      .map(([userId, amount]) => ({ userId, amount: roundMoney(amount) }))
      .filter(({ amount }) => amount > SETTLEMENT_THRESHOLD)
      .sort((a, b) => b.amount - a.amount || a.userId.localeCompare(b.userId));

    let debtorIndex = 0;
    let creditorIndex = 0;
    while (debtorIndex < debtors.length && creditorIndex < creditors.length) {
      const debtor = debtors[debtorIndex];
      const creditor = creditors[creditorIndex];
      if (debtor === undefined || creditor === undefined) break;

      const payment = roundMoney(Math.min(debtor.amount, creditor.amount));
      if (payment > SETTLEMENT_THRESHOLD) {
        suggestions.push({
          fromUserId: debtor.userId,
          toUserId: creditor.userId,
          amount: payment,
          currency,
        });
      }

      debtor.amount = roundMoney(debtor.amount - payment);
      creditor.amount = roundMoney(creditor.amount - payment);
      if (debtor.amount <= SETTLEMENT_THRESHOLD) debtorIndex++;
      if (creditor.amount <= SETTLEMENT_THRESHOLD) creditorIndex++;
    }
  }

  return suggestions;
}

function rateFor(currency: string, rates: Readonly<RateSnapshots>): RateSnapshot {
  // USD is the base: one USD is always one USD, even with no stored snapshot.
  if (currency === "USD" && rates[currency] === undefined) {
    return { rateToUsd: 1, asOf: "", estimated: false };
  }

  const snapshot = rates[currency];
  if (snapshot === undefined) {
    throw new Error(`Missing historical exchange rate for ${currency}`);
  }
  return snapshot;
}

/**
 * Convert a per-currency amount map into one display currency using the
 * historical USD-base rate snapshot for each currency. `estimated` is true if
 * any rate actually used was an estimated (nearest-date) snapshot.
 */
export function convertToDisplay(
  amountByCurrency: Readonly<Record<string, number>>,
  rates: Readonly<RateSnapshots>,
  displayCurrency: string,
): DisplayConversion {
  let totalUsd = 0;
  let estimated = false;

  for (const [currency, amount] of Object.entries(amountByCurrency)) {
    if (!Number.isFinite(amount) || amount === 0) continue;
    const rate = rateFor(currency, rates);
    totalUsd += amount / rate.rateToUsd;
    estimated = estimated || rate.estimated;
  }

  const displayRate = rateFor(displayCurrency, rates);
  return {
    value: totalUsd * displayRate.rateToUsd,
    estimated: estimated || displayRate.estimated,
  };
}

/** Net in minus out per currency, ignoring soft-deleted entries. */
export function groupBalancesByCurrency(
  entries: readonly LedgerEntry[],
): Record<string, number> {
  const totals = new Map<string, number>();

  for (const entry of entries) {
    if (!isLive(entry)) continue;
    totals.set(entry.currency, (totals.get(entry.currency) ?? 0) + signedAmount(entry));
  }

  return Object.fromEntries(totals);
}
