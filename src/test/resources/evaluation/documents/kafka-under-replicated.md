## Symptoms
Producers with `acks=all` receive `NotEnoughReplicasException`. The metric `UnderReplicatedPartitions` is above zero.

## Diagnosis
Find the broker that is missing from the in-sync replicas with `kafka-topics.sh --describe --under-replicated-partitions`.

## Mitigation
Restart the missing broker and wait until it has caught up. Do not lower `min.insync.replicas` to make the errors go away, because acknowledged orders could then be lost.
