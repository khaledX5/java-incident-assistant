## Summary
On 14 March, 212 customers were charged twice for one order.

## Root cause
The checkout service sent a payment again after a timeout, but created a new idempotency key for each attempt. The provider had already completed the first one.

## Resolution
All second charges were refunded on the same day.

## Lessons
The idempotency key is now derived from the order number, so every attempt for one order uses the same key.
