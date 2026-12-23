## Symptoms
Response times jump from 50 ms to several seconds every few minutes, on all endpoints at once. CPU use is high at the same moments.

## Diagnosis
Open the GC log and look for `Pause Full`. A cache without a size limit fills the old generation until the collector has to stop everything.

## Mitigation
Restart the pods one by one to win time, then limit the cache with `maximumSize`.

## Prevention
Alert when the heap stays above 85 percent after a collection.
