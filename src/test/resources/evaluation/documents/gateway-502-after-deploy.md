## Symptoms
For about a minute after each release, a small share of requests ends in `502 Bad Gateway` with `upstream prematurely closed connection`.

## Diagnosis
The old pods stop before the gateway has taken them out of rotation, so requests are sent to a process that is already gone.

## Mitigation
Roll out one pod at a time and wait 30 seconds between them.

## Prevention
Enable graceful shutdown and add a `preStop` hook that sleeps for 10 seconds.
