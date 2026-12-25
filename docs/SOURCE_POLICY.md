# Configuration source policy

The app has ten maintainer-configured HTTPS source slots, separate from the main server catalogue. In this milestone, each direct source URL must point to one WireGuard .conf text file. One source file imports one profile.

Allowed source hosts:
- github.com
- raw.githubusercontent.com
- gist.githubusercontent.com

Redirects are followed manually and revalidated; only allowed HTTPS hosts are accepted. Downloads are limited to 64 KiB.

## Important limitations

A URL that passes validation is not proof of ownership, permission, integrity or endpoint security. Public repositories may expose the private key in a WireGuard client configuration. Only import sources whose publisher has explicitly authorized this use and whose server operator permits it.

Large subscription files with many different proxy URI formats are not parsed by this first WireGuard-only implementation. Do not label unsupported VLESS, VMess or Shadowsocks entries as tested or safe.

Country labels must come from an independent IP-geolocation lookup of the actual endpoint. Until that lookup is implemented, show the country as unknown rather than guessing from a repository title or filename.
