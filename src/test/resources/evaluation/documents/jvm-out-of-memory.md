## Symptoms
Pods restart with the reason `OOMKilled` and exit code 137. The application log simply stops, without a stack trace.

## Diagnosis
The kernel ended the process because the container went over its memory limit. The heap may look healthy: threads, metaspace and direct buffers are counted as well.

## Mitigation
Raise the memory limit of the container, or lower `MaxRAMPercentage` from 90 to 70 so that memory outside the heap has room.

## Prevention
Record native memory with `-XX:NativeMemoryTracking=summary` during load tests.
