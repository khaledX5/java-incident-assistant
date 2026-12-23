## Summary
On 2 May, product search took more than eight seconds for most of the morning.

## Root cause
A bulk import changed 40 percent of the product table overnight. The planner still used the old statistics and chose a sequential scan instead of the index.

## Resolution
Running `ANALYZE products` brought the response time back to 90 ms.

## Lessons
The import job now ends with `ANALYZE`, and there is an alert on the 95th percentile of the search time.
