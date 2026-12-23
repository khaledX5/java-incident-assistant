## Symptoms
Customers cannot pay by card. The metric `payment_errors_total` rises and the log shows `PSP-4031` for every attempt.

## Diagnosis
Open the status page of the provider. `PSP-4031` means that they did not answer in time, `PSP-4010` means that our credentials were refused.

## Mitigation
Switch the flag `payments.provider` to `secondary`. New payments go through the second provider within a minute.

## Follow-up
Run the reconciliation job afterwards. Payments that timed out may still have been charged.
