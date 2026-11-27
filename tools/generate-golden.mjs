/**
 * Generate android/app/src/test/resources/balance-golden.json from the LIVE web
 * balance engine. The web source is read-only: it is transpiled in memory and
 * executed, never edited.
 *
 * Usage (from repo root): node android/tools/generate-golden.mjs
 * Requires the repo's existing TypeScript devDependency.
 */
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { createRequire } from "node:module";
import path from "node:path";

const require = createRequire(import.meta.url);
const ts = require("typescript");
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");
const sourcePath = path.join(root, "src/lib/balance/index.ts");

const transpiled = ts.transpileModule(readFileSync(sourcePath, "utf8"), {
  compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
}).outputText;
const engine = await import(
  "data:text/javascript;base64," + Buffer.from(transpiled).toString("base64")
);

const entry = (o) => ({
  id: "entry", user_id: "owner", source: "personal", currency: "USD",
  fx_rate_to_usd: 1, date: "2026-01-01", amount: 100, direction: "in", ...o,
});
const expense = (o) => ({ payer_user_id: "alice", split_rule: "equal", ...o });
const share = (o) => ({ paid_amount: 0, ...o });
const settle = (o) => ({ ...o });

const cases = [];
const argOrder = {
  computeAccountBalance: ["entries", "accountId", "openingBalance"],
  computeContactBalance: ["entries", "contactId"],
  computeSplitNet: ["expenses", "shares", "settlements", "memberId", "currency"],
  simplifyDebts: ["balances"],
  convertToDisplay: ["amountByCurrency", "rates", "displayCurrency"],
  groupBalancesByCurrency: ["entries"],
};
const argsFor = (fn, input) => argOrder[fn].map((key) => input[key]);
// Expected values come from the live engine, never from hand-typed constants.
const add = (id, fn, input) => cases.push({
  id, function: fn, input, expected: engine[fn](...argsFor(fn, input)),
});
const throws = (id, fn, input, messageContains) => {
  let message = null;
  try {
    engine[fn](...argsFor(fn, input));
  } catch (error) {
    message = error.message;
  }
  if (message === null) throw new Error(`case ${id} was expected to throw`);
  cases.push({ id, function: fn, input, throws: true, messageContains, message });
};

// --- Account balance ---
add("account-income-expense-opening", "computeAccountBalance", {
  entries: [
    entry({ id: "salary", account_id: "checking", amount: 2000, direction: "in" }),
    entry({ id: "coffee", account_id: "checking", amount: 5, direction: "out" }),
    entry({ id: "rent", account_id: "checking", amount: 800, direction: "out" }),
    entry({ id: "savings-in", account_id: "savings", amount: 100, direction: "in" }),
  ], accountId: "checking", openingBalance: 250,
}, 1445);
add("account-no-entries", "computeAccountBalance", { entries: [], accountId: "missing" }, 0);
add("account-soft-delete", "computeAccountBalance", {
  entries: [
    entry({ id: "live", account_id: "checking", amount: 100 }),
    entry({ id: "del-in", account_id: "checking", amount: 500, deleted_at: "2026-02-01T00:00:00Z" }),
    entry({ id: "del-out", account_id: "checking", amount: 40, direction: "out", deleted_at: "2026-02-02T00:00:00Z" }),
  ], accountId: "checking",
}, 100);
add("account-transfer-paired", "computeAccountBalance", {
  entries: [
    entry({ id: "leg-out", account_id: "checking", amount: 200, direction: "out", transfer_pair_id: "t1" }),
    entry({ id: "leg-in", account_id: "savings", amount: 200, direction: "in", transfer_pair_id: "t1" }),
  ], accountId: "savings",
}, 200);

// --- Contact balance ---
add("contact-you-gave", "computeContactBalance", {
  entries: [entry({ id: "gave", source: "ledger", contact_id: "c1", amount: 300 })], contactId: "c1",
}, 300);
add("contact-you-got", "computeContactBalance", {
  entries: [entry({ id: "got", source: "ledger", contact_id: "c1", amount: 120, direction: "out" })], contactId: "c1",
}, -120);
add("contact-net-with-deleted-and-other", "computeContactBalance", {
  entries: [
    entry({ id: "g1", source: "ledger", contact_id: "c1", amount: 300 }),
    entry({ id: "g2", source: "ledger", contact_id: "c1", amount: 120, direction: "out" }),
    entry({ id: "del", source: "ledger", contact_id: "c1", amount: 999, deleted_at: "2026-03-01T00:00:00Z" }),
    entry({ id: "other", source: "ledger", contact_id: "c2", amount: 700 }),
  ], contactId: "c1",
}, 180);

// --- Split net ---
const dinner = expense({ id: "dinner", amount: 100, currency: "USD" });
const dinnerShares = [
  share({ id: "a", split_expense_id: "dinner", user_id: "alice", share_amount: 50, paid_amount: 100, currency: "USD" }),
  share({ id: "b", split_expense_id: "dinner", user_id: "bob", share_amount: 50, currency: "USD" }),
];
add("split-payer-and-member", "computeSplitNet", {
  expenses: [dinner], shares: dinnerShares, settlements: [], memberId: "alice", currency: "USD",
}, 50);
add("split-member-negative", "computeSplitNet", {
  expenses: [dinner], shares: dinnerShares, settlements: [], memberId: "bob", currency: "USD",
}, -50);
for (const [rule, payerShare] of [["equal", 60], ["exact", 75], ["shares", 80], ["percent", 90]]) {
  add(`split-rule-${rule}`, "computeSplitNet", {
    expenses: [expense({ id: "e", amount: 100, currency: "USD", split_rule: rule })],
    shares: [
      share({ id: "p", split_expense_id: "e", user_id: "alice", share_amount: payerShare, paid_amount: 100, currency: "USD" }),
      share({ id: "o", split_expense_id: "e", user_id: "bob", share_amount: 100 - payerShare, currency: "USD" }),
    ],
    settlements: [], memberId: "alice", currency: "USD",
  }, 100 - payerShare);
}
add("split-full-settlement", "computeSplitNet", {
  expenses: [dinner], shares: dinnerShares,
  settlements: [settle({ id: "s", from_user_id: "bob", to_user_id: "alice", amount: 50, currency: "USD" })],
  memberId: "alice", currency: "USD",
}, 0);
add("split-partial-settlement", "computeSplitNet", {
  expenses: [dinner], shares: dinnerShares,
  settlements: [settle({ id: "s", from_user_id: "bob", to_user_id: "alice", amount: 20, currency: "USD" })],
  memberId: "bob", currency: "USD",
}, -30);
add("split-contact-member", "computeSplitNet", {
  expenses: [dinner],
  shares: [share({ id: "c", split_expense_id: "dinner", contact_id: "contact-1", share_amount: 25, currency: "USD" })],
  settlements: [], memberId: "contact-1", currency: "USD",
}, -25);
add("split-ignores-deleted-expense", "computeSplitNet", {
  expenses: [expense({ id: "deleted", amount: 500, currency: "USD", deleted_at: "2026-04-01T00:00:00Z" })],
  shares: [share({ id: "ds", split_expense_id: "deleted", user_id: "bob", share_amount: 500, currency: "USD" })],
  settlements: [], memberId: "bob", currency: "USD",
}, 0);
const multiExpenses = [expense({ id: "usd", amount: 100, currency: "USD" }), expense({ id: "inr", amount: 1000, currency: "INR" })];
const multiShares = [
  share({ id: "ua", split_expense_id: "usd", user_id: "alice", share_amount: 50, paid_amount: 100, currency: "USD" }),
  share({ id: "ia", split_expense_id: "inr", user_id: "alice", share_amount: 500, paid_amount: 1000, currency: "INR" }),
];
const multiSettlements = [
  settle({ id: "us", from_user_id: "bob", to_user_id: "alice", amount: 10, currency: "USD" }),
  settle({ id: "is", from_user_id: "bob", to_user_id: "alice", amount: 100, currency: "INR" }),
];
add("split-multicurrency-usd", "computeSplitNet", {
  expenses: multiExpenses, shares: multiShares, settlements: multiSettlements, memberId: "alice", currency: "USD",
}, 40);
add("split-multicurrency-inr", "computeSplitNet", {
  expenses: multiExpenses, shares: multiShares, settlements: multiSettlements, memberId: "alice", currency: "INR",
}, 400);
add("split-inferred-single-currency", "computeSplitNet", {
  expenses: [dinner], shares: dinnerShares, settlements: [], memberId: "alice",
}, 50);
throws("split-refuses-mixed-currency-inference", "computeSplitNet", {
  expenses: multiExpenses, shares: multiShares, settlements: [], memberId: "alice",
}, "multiple currencies");

// --- Simplify debts ---
add("simplify-greedy", "simplifyDebts", {
  balances: [
    { fromUserId: "bob", toUserId: "alice", amount: 10, currency: "USD" },
    { fromUserId: "carol", toUserId: "alice", amount: 40, currency: "USD" },
    { fromUserId: "bob", toUserId: "dave", amount: 20, currency: "USD" },
    { fromUserId: "carol", toUserId: "dave", amount: 10, currency: "USD" },
  ],
}, [
  { fromUserId: "carol", toUserId: "alice", amount: 50, currency: "USD" },
  { fromUserId: "bob", toUserId: "dave", amount: 30, currency: "USD" },
]);
add("simplify-signed-net", "simplifyDebts", {
  balances: [
    { userId: "bob", amount: -10.104, currency: "USD" },
    { userId: "alice", amount: 10.104, currency: "USD" },
  ],
}, [{ fromUserId: "bob", toUserId: "alice", amount: 10.1, currency: "USD" }]);
add("simplify-floating-dust", "simplifyDebts", {
  balances: [
    { userId: "bob", amount: -0.3, currency: "USD" },
    { userId: "alice", amount: 0.1 + 0.2, currency: "USD" },
  ],
}, [{ fromUserId: "bob", toUserId: "alice", amount: 0.3, currency: "USD" }]);
add("simplify-never-crosses-currency", "simplifyDebts", {
  balances: [
    { fromUserId: "bob", toUserId: "alice", amount: 500, currency: "INR" },
    { fromUserId: "bob", toUserId: "alice", amount: 5, currency: "USD" },
    { fromUserId: "carol", toUserId: "alice", amount: 300, currency: "INR" },
  ],
}, [
  { fromUserId: "bob", toUserId: "alice", amount: 500, currency: "INR" },
  { fromUserId: "carol", toUserId: "alice", amount: 300, currency: "INR" },
  { fromUserId: "bob", toUserId: "alice", amount: 5, currency: "USD" },
]);
add("simplify-below-threshold", "simplifyDebts", {
  balances: [
    { userId: "bob", amount: -0.01, currency: "USD" },
    { userId: "alice", amount: 0.01, currency: "USD" },
  ],
}, []);

// --- FX conversion ---
const rates = {
  USD: { rateToUsd: 1, asOf: "2026-01-01", estimated: false },
  INR: { rateToUsd: 83, asOf: "2026-01-01", estimated: false },
  EUR: { rateToUsd: 0.92, asOf: "2026-01-01", estimated: false },
};
add("convert-through-usd", "convertToDisplay", {
  amountByCurrency: { USD: 100, INR: 830 }, rates, displayCurrency: "EUR",
}, { value: 101.2, estimated: false });
add("convert-estimated-source", "convertToDisplay", {
  amountByCurrency: { USD: 100, INR: 830 },
  rates: { ...rates, INR: { rateToUsd: 83, asOf: "2025-12-28", estimated: true } },
  displayCurrency: "EUR",
}, { value: 101.2, estimated: true });
add("convert-usd-base-without-snapshot", "convertToDisplay", {
  amountByCurrency: { USD: 42 }, rates: {}, displayCurrency: "USD",
}, { value: 42, estimated: false });
throws("convert-refuses-missing-rate", "convertToDisplay", {
  amountByCurrency: { INR: 100 }, rates: {}, displayCurrency: "USD",
}, "INR");

// --- Per-currency totals ---
add("group-by-currency", "groupBalancesByCurrency", {
  entries: [
    entry({ id: "usd-in", currency: "USD", amount: 100 }),
    entry({ id: "usd-out", currency: "USD", amount: 30, direction: "out" }),
    entry({ id: "inr-in", currency: "INR", amount: 5000 }),
    entry({ id: "inr-out", currency: "INR", amount: 2000, direction: "out" }),
    entry({ id: "del", currency: "EUR", amount: 700, deleted_at: "2026-05-01T00:00:00Z" }),
  ],
}, { USD: 70, INR: 3000 });
add("group-zero-currency-retained", "groupBalancesByCurrency", {
  entries: [
    entry({ id: "in", currency: "USD", amount: 10 }),
    entry({ id: "out", currency: "USD", amount: 10, direction: "out" }),
  ],
}, { USD: 0 });
add("group-empty", "groupBalancesByCurrency", { entries: [] }, {});

const fixture = {
  generatedBy: "android/tools/generate-golden.mjs",
  source: "src/lib/balance/index.ts (read-only, transpiled in memory)",
  generatedAt: new Date().toISOString(),
  cases,
};
const out = path.join(root, "android/app/src/test/resources/balance-golden.json");
mkdirSync(path.dirname(out), { recursive: true });
writeFileSync(out, JSON.stringify(fixture, null, 2) + "\n");
console.log(`wrote ${path.relative(root, out)} with ${cases.length} golden cases`);
