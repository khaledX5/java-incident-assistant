## Summary
On 19 June, services could not reach each other for 25 minutes and logged `UnknownHostException`.

## Root cause
A change to the cluster lowered the memory limit of CoreDNS. Its pods were ended by the kernel under normal load, and names could not be resolved.

## Resolution
The change was rolled back and CoreDNS was scaled from two to four replicas.

## Lessons
Changes to cluster components now go to staging first and stay there for a day.
