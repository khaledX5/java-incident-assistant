## Symptoms
Requests take exactly 30 seconds and then fail with `HikariPool-1 - Connection is not available, request timed out after 30000ms`. The database itself is calm.

## Diagnosis
Compare `hikaricp_connections_active` with the pool size. If the pool is full while the database has few running queries, the code holds a connection during a slow call to another system.

## Mitigation
Turn off the feature flag of the slow call. Raising the pool size only moves the problem to the database.

## Prevention
Never call a remote API inside a transaction. Enable `leakDetectionThreshold` in staging.
