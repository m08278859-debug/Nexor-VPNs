# Security model

Nexor VPN uses a fail-closed policy for automatic selection.

- Only candidates graded `PASS` may be automatically selected.
- `REVIEW` candidates are excluded from automatic selection.
- `BLOCK` candidates are rejected.
- HTTPS is required for configuration sources.
- Cleartext application traffic is disabled in the Android manifest.
- Configuration URLs are stored locally in app preferences. Do not commit VPN credentials or private keys.

## Important limits

A configuration audit is not a trust guarantee. A technically valid encrypted tunnel does not prove that the server operator is honest. The operator may observe connection metadata and may control traffic after it exits the tunnel.

The current project is an early client scaffold. It does not yet establish a VPN tunnel, perform a real endpoint handshake, measure live speed, verify signed source snapshots, or provide DNS leak protection / kill switch. Do not describe the current build as a functioning or production-secure VPN.

Before production use, integrate a maintained tunnel engine, verify its licensing and Android APIs, implement certificate / key handling, test IPv4 and IPv6 routing, DNS behavior, reconnect and failure handling, and conduct an independent security review.
