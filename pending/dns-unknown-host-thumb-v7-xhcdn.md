# Pending: `UnknownHostException` for `thumb-v7.xhcdn.com`

- **Status:** PENDING — rechecked 2026-11-30; the failure was transient, the host resolves and serves the file again. User will decide the final action.
- **Recorded:** 2026-11-29
- **Rechecked:** 2026-11-30
- **Reported by:** user (download fails with "Server Not Found")

## Symptom

Downloading this URL fails:

```
https://thumb-v7.xhcdn.com/a/d4QD-7hYMwl-X2sI2MP-JQ/026/064/147/526x298.94.3.4.t.webm
```

Error payload:

```json
{
  "link": "https://thumb-v7.xhcdn.com/a/d4QD-7hYMwl-X2sI2MP-JQ/026/064/147/526x298.94.3.4.t.webm",
  "reason": {
    "title": "Server Not Found",
    "description": "The server address could not be resolved. This usually means the domain name is incorrect, the server is down, or there is a DNS issue on your network.",
    "suggestion": "Ensure you are connected to the internet, verify the download URL, and try again. If the issue continues, try switching networks.",
    "throwableName": "java.net.UnknownHostException",
    "throwableMessage": "thumb-v7.xhcdn.com"
  }
}
```

## Findings

1. The domain **is globally resolvable**:
   - `dig +short @8.8.8.8 thumb-v7.xhcdn.com` → `cdn82020935.ahacdn.me`, `45.133.44.12`, `45.133.44.13`
   - Same result with `1.1.1.1` and `9.9.9.9`.
2. On 2026-11-29 it **did not resolve on this machine's system DNS**:
   - `getent hosts thumb-v7.xhcdn.com` → no result
   - `dig thumb-v7.xhcdn.com` → `SERVFAIL` from `127.0.0.53`
   - `curl -I <url>` → `curl: (6) Could not resolve host: thumb-v7.xhcdn.com`
   On 2026-11-30 this was **transient**: `nslookup` via `127.0.0.53` now returns the same answer as public DNS (see Recheck below).
3. The file itself is reachable when DNS is bypassed:
   - `curl --resolve thumb-v7.xhcdn.com:443:45.133.44.12 -I <url>` → `HTTP/200`, `content-type: video/webm`
4. App code path:
   - `UnknownHostErrorMapper` maps `UnknownHostException` → "Server Not Found".
   - Default DNS mode is `System` (`DnsSettings.mode = System`, `DNSOption.System → Platform.get().systemDns`).
   - OkHttp is wired with `.dns(appDns)` in `android/di/Di.kt`.
   - No host-specific handling for `xhcdn.com` exists in the codebase.
5. DoH endpoints are reachable from this environment (`cloudflare-dns.com/dns-query`, `dns.google/dns-query`, `1.1.1.1/dns-query`, `8.8.8.8/dns-query` all respond).

## Recheck (2026-11-30)

- `nslookup thumb-v7.xhcdn.com` (server `127.0.0.53`) → `cdn82020935.ahacdn.me`, `45.133.44.12`, `45.133.44.13`
- `nslookup thumb-v7.xhcdn.com 8.8.8.8` → same IPs
- `curl -I <url>` (plain, no `--resolve`) → `HTTP 200`, `remote_ip=45.133.44.12`
- `curl --resolve thumb-v7.xhcdn.com:443:45.133.44.12 -I <url>` → `HTTP 200`, `content-type: video/webm`

So the earlier `SERVFAIL` was a temporary resolver glitch, not a dead domain and not a permanent ISP block.

## Conclusion

Link and server are fine. The 2026-11-29 failure came from a **transient local/system DNS failure** while the app uses System DNS by default. It cleared on its own by 2026-11-30. Not an app code bug. An app-side DoH option would still prevent this whole class of failure.

## Immediate workaround (no code change)

App → **Settings → DNS → DNS Over HTTPS** → URL:

```
https://cloudflare-dns.com/dns-query
```

(or `https://1.1.1.1/dns-query` / `https://dns.google/dns-query`), then retry the download. `AppDns` picks up the new option automatically.

Alternatively fix the system/router DNS to use `1.1.1.1` or `8.8.8.8`.

## Candidate improvements (NOT implemented — awaiting user decision)

1. Show a "Turn on DNS Over HTTPS" action in the `UnknownHostException` error dialog.
2. Add ready-made DoH presets (Cloudflare / Google) in DNS settings instead of manual URL entry.
3. Optional auto-retry via DoH once when System DNS returns `UnknownHostException`.
4. Include the active DNS delegate in error diagnostics.

## Note

User also mentioned "ek chota sa masla aur hai" (one more small issue) but did not share its details yet. Add a separate entry here when the details are provided.
