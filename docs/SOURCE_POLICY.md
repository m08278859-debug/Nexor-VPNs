# Configuration source policy

The app reserves ten source slots. Source URLs are configured in a separate settings screen and are kept off the main server-selection screen.

Allowed URL hosts in the first scaffold:
- `github.com`
- `raw.githubusercontent.com`
- `gist.githubusercontent.com`

Only HTTPS URLs using the standard port are accepted by the local URL-shape validator.

## What URL validation does not prove

A valid GitHub URL does not prove that the repository owner controls the VPN endpoint, that a configuration is safe or current, that the endpoint operator is trustworthy, that a configuration has not been replaced, or that use of the endpoint is authorized.

Do not automatically import arbitrary public proxy lists. Review repository ownership, license and usage terms, file history, configuration format, and endpoint provenance. Prefer endpoints whose operators explicitly authorize public use. Never embed private keys or credentials in this repository.

Country names in the app must be based on a fresh, independent IP-geolocation lookup of the actual endpoint. If the country cannot be verified, show "Unknown". Do not infer a server country from a repository title or filename.
