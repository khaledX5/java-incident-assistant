## Symptoms
Services log `FATAL: sorry, too many clients already` (SQLSTATE 53300). New requests fail while old ones keep running.

## Diagnosis
Group `pg_stat_activity` by `application_name` and `state`. Many sessions in `idle in transaction` point to code that opens a transaction and then waits for something else.

## Mitigation
End sessions that have been idle in a transaction for more than five minutes with `pg_terminate_backend`. Then restart the service that opened them.

## Prevention
Set `idle_in_transaction_session_timeout` and keep the sum of all pool sizes below `max_connections`.
