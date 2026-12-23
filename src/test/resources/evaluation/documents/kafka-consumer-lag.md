## Symptoms
The alert `KafkaConsumerLagHigh` fires and orders appear in the back office minutes after they were placed.

## Diagnosis
Look at the lag of each partition. If all of them grow, the consumers are too slow. If only one grows, a single message or a hot key is blocking it.

## Mitigation
When all partitions lag, add consumer instances up to the number of partitions. When one partition lags, find the failing record in the logs and move it to the dead-letter topic.

## Prevention
Alert on the age of the oldest unread message, not only on the number of messages.
