# Nexor VPN security model

## Tunnel implementation

The Android app embeds the official WireGuard tunnel library and uses its GoBackend to create and control a system VPN tunnel through Android's VpnService. The app requests Android VPN consent before trying to connect.

The UI only displays Connected after it observes received traffic over the tunnel. The interface being created by Android alone is not treated as proof of a working remote connection.

## Proton VPN provider flow

The in-app Proton VPN card opens Proton's official configuration portal in the system browser. The user generates and downloads their own WireGuard .conf file, then chooses it in Nexor's file picker. Nexor does not collect Proton passwords, retain browser sessions or call undocumented Proton account endpoints.

This is a guided compatibility flow, not a Proton partnership or direct API integration. See Proton's published [WireGuard configuration instructions](https://protonvpn.com/support/wireguard-configurations).

## Configuration checks

Imported WireGuard profiles are rejected unless they:
- parse as a WireGuard configuration;
- contain exactly one peer and a configured endpoint;
- contain at least one interface address and DNS server;
- contain IPv4 and IPv6 default routes;
- do not include per-app inclusion/exclusion rules unsupported by this first version.

These checks are structural safeguards, not a security certification.

## Secret storage

- Imported configuration text, including its private key, is stored as AES-GCM ciphertext.
- The AES key is generated in Android Keystore and is not stored in the repository or as a plaintext preference.
- The app disables Android backup and cleartext traffic.
- Never write configuration text or private keys to logs, analytics or crash reports.

## Server and source trust

A public GitHub URL does not prove that the publisher owns the VPN endpoint or has permission to share it. Publicly exposed WireGuard .conf files may contain the private key of the generated client configuration. Only import sources whose publisher has explicitly authorized this use and whose server operator permits it.

A successful WireGuard tunnel test does not prove that its operator is trustworthy. The operator can observe connection metadata and control traffic after it leaves the tunnel. Do not use unknown public VPN operators for sensitive accounts or data.

## Automatic selection

Automatic selection is limited to profiles the user approved, successfully connected to before, tested for quality and measured within the last 30 days. It requires latency, jitter, packet-loss and throughput measurements. Unknown or unmeasured profiles are not selected in the background.

The current quality check sends three small HTTPS requests to connectivitycheck.gstatic.com and downloads up to 1 MiB from speed.cloudflare.com. These measurements are approximate and are used for relative ranking only.

## Not yet production-certified

The project still requires device testing for:
- DNS routing and leak behavior on real Android devices;
- IPv4 and IPv6 behavior across Wi-Fi/mobile handoffs;
- tunnel reconnect, process death, revocation and Android Always-on / lockdown;
- battery use and Android vendor background restrictions;
- dependency/licence review and independent security review.

Do not advertise the current app as anonymous, fully secure, or production-ready.
