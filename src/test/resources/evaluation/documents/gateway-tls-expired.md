## Symptoms
Mobile apps cannot connect and browsers show a security warning. `curl` prints `certificate has expired`.

## Diagnosis
Check the end date with `openssl s_client -connect api.example.com:443 | openssl x509 -noout -enddate`.

## Mitigation
Run the `renew-certificate` job and reload the gateway. Clients recover on their own, no restart of the services is needed.

## Prevention
Alert 21 days before a certificate runs out.
