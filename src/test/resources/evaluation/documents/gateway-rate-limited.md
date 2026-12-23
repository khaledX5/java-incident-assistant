## Symptoms
One partner reports that most of their calls are answered with `429 Too Many Requests`.

## Diagnosis
Search the gateway log for their API key and compare the number of calls with their plan. A sudden jump usually means a retry loop without a pause on their side.

## Mitigation
Ask the partner to back off between attempts. For an agreed campaign, raise their quota for a limited time with `quota set --until`.
