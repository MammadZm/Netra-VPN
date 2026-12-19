# Nginx TLS terminator

`netra.conf` terminates HTTPS for the API and proxies only to the `api` Compose
service. It is used by `infrastructure/docker/docker-compose.prod.yml`.

1. Provision a certificate for your real domain and place it at:
   - `infrastructure/nginx/certs/fullchain.pem`
   - `infrastructure/nginx/certs/privkey.pem`
2. Replace `server_name _;` in `netra.conf` with the deployment domain.
3. Keep certificate files out of Git (`*.pem` is ignored). Use a secret manager or
   your certificate automation tooling to provision them on the host.

TLS is mandatory in production: the Android release build disallows cleartext HTTP
through `network_security_config.xml` and production settings reject debug mode.
