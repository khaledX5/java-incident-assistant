## Symptoms
The cache hit rate drops, the database gets three times its normal load, and customers are logged out at random.

## Diagnosis
Run `INFO stats` and watch `evicted_keys`. Sessions and cached pages share one Redis, and with `allkeys-lru` a wave of cached pages pushes the sessions out.

## Mitigation
Delete the cached pages with `SCAN` and `UNLINK`. Do not use `KEYS`, it blocks the server.

## Prevention
Keep sessions in their own Redis with the policy `noeviction`.
