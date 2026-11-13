## Wallet Service: what it does

The Wallet Service owns **accounts and balances**. It's the only service allowed to change a balance, and its main promise is that money is never created, destroyed, or overdrawn, even when requests collide.

## What it can do after slice 3a (what you're building now)

| Function | Endpoint | What happens |

| Create an account | `POST /accounts`     | Makes an account for an owner in one currency, starting at zero balance and `ACTIVE` |
| Get an account    | `GET /accounts/{id}` | Returns the account and its current balance                                          |

The entity already knows how to credit, debit, suspend, and close an account, but nothing exposes those yet.

## What it will do after the remaining slices

|    | Function | Notes |
| 3b | Credit an account | Adds money, and records a history row |
| 3b | Debit an account | Removes money, rejected if the balance is too low, and records a history row |
| 3b | List an account's transactions | Shows every balance change, with the resulting balance and the reason |
| 3c | Idempotent credit and debit | Repeating the same request changes the balance only once |
| 3c | Safe concurrent debits | Twenty simultaneous debits can never overdraw the account |
| 3d | Transfer between two wallets | Both sides succeed or neither does, even when transfers run in opposite directions |

## Rules it enforces

- Amounts must be positive.
- The request's currency must match the account's.
- No overdraft.
- Suspended or closed accounts can't move money.
- The history always adds up to the current balance.

## Where it fits in the whole system

- **Payment Service** records that a payment was requested. It doesn't move money.
- **Wallet Service** moves the money between accounts.
- **Ledger Service** (Step 4) keeps the permanent double-entry record of what happened.
- **Order Service** (Step 8) will ask Wallet to hold or release funds as part of the saga.

Right now Payment and Wallet don't talk to each other. They connect later through Kafka events, so for now treat Wallet as a standalone service you can test through Postman.