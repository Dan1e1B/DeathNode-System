# Live demo

Keep 4 terminals visible: proxy logs, server logs, and 2 client terminals.

IP/ports:
- Proxy: `https://192.168.4.1:8081`
- Server: `https://192.168.3.2:8080`

## 1) Normal usage (CLI)

### Client 1
```bash
./scripts/run/Client.sh
```

Choose:
- Option 1: Write a report

### Client 2
```bash
./scripts/run/Client.sh
```

Choose:
- Option 2: Synchronize

Check the proxy and server logs.

## 2) Save one real envelope to reuse

### Client 1
```bash
tail -n 1 data/deathnode-client/node-1/logs/1/log.ndjson > /home/linux/demo-envelope.json
```

## 3) mTLS (unauthenticated vs authenticated)

Run the unauthenticated request, then the authenticated request.

Unauthenticated (should fail TLS):

### Client 1
```bash
curl -vk https://192.168.4.1:8081/directory/nodes
```

Authenticated (should return an HTTP response):

### Client 1
```bash
curl -vk --cacert security/tls/ca/ca.crt.pem --cert-type P12 --cert security/tls/client/client.p12:deathnode \
  https://192.168.4.1:8081/directory/nodes
```

## 4) Tamper detection (proxy rejects)

Make a copy, edit the `node_id`, then resend it.

### Client 1
```bash
cp /home/linux/demo-envelope.json /home/linux/demo-envelope-tampered.json
```

Edit the `node_id` in `/home/linux/demo-envelope-tampered.json`.

### Client 1
```bash
curl -sk --cacert security/tls/ca/ca.crt.pem --cert-type P12 --cert security/tls/client/client.p12:deathnode \
  -H 'Content-Type: application/json' --data @/home/linux/demo-envelope-tampered.json \
  -w "status=%{http_code}\n" \
  https://192.168.4.1:8081/sync
```

## 5) Abuse controls (rate limit + ban)

Restart the proxy with aggressive thresholds, then send a burst of requests to `/sync`.

Start proxy with low thresholds:

### Proxy
```bash
PROXY_ABUSE_RATE_LIMIT_MAX_REQUESTS=5 \
PROXY_ABUSE_RATE_LIMIT_WINDOW_SECONDS=10 \
PROXY_ABUSE_BAN_SECONDS=30 \
./scripts/run/Proxy.sh
```

Burst:

### Client 1
```bash
for i in $(seq 1 10); do
  curl -sk --cacert security/tls/ca/ca.crt.pem --cert-type P12 --cert security/tls/client/client.p12:deathnode \
    -H 'Content-Type: application/json' --data @/home/linux/demo-envelope.json \
    -o /dev/null -w "req=$i status=%{http_code}\n" \
    https://192.168.4.1:8081/sync
done
```

## 6) Manual ban/unban

Enable proxy admin and ban node 1.

Start proxy with admin enabled:

### Proxy
```bash
PROXY_ADMIN_ENABLED=true PROXY_ADMIN_TOKEN='deathadmin' ./scripts/run/Proxy.sh
```

Ban node 1 for 60s:

### Client 1
```bash
curl -sk --cacert security/tls/ca/ca.crt.pem --cert-type P12 --cert security/tls/client/client.p12:deathnode \
  -H 'X-Admin-Token: deathadmin' \
  -X POST 'https://192.168.4.1:8081/admin/bans/1?seconds=60'
```

Prove it blocks `/sync`:

### Client 1
```bash
curl -sk --cacert security/tls/ca/ca.crt.pem --cert-type P12 --cert security/tls/client/client.p12:deathnode \
  -H 'Content-Type: application/json' --data @/home/linux/demo-envelope.json \
  -w "status=%{http_code}\n" \
  https://192.168.4.1:8081/sync
```

Unban:

### Client 1
```bash
curl -sk --cacert security/tls/ca/ca.crt.pem --cert-type P12 --cert security/tls/client/client.p12:deathnode \
  -H 'X-Admin-Token: deathadmin' \
  -X DELETE 'https://192.168.4.1:8081/admin/bans/1'
```

