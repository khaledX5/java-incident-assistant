## Symptoms
Consumers log `CommitFailedException` and the group keeps switching between `PreparingRebalance` and `Stable`. The same messages are handled again and again.

## Diagnosis
The consumer needs longer for one batch than `max.poll.interval.ms` allows, so the broker removes it from the group and gives its partitions away.

## Mitigation
Lower `max.poll.records` to 50 and restart the consumers one at a time.

## Prevention
Measure how long one batch takes and alert when it reaches half of the allowed interval.
