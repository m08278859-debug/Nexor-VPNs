# Nexor VPN

Nexor VPN is an Android VPN-client project focused on transparent configuration review and profile-based server selection.

> **Current status: Android UI and selection-policy scaffold. This is not yet a working VPN.** The app does not establish a VPN tunnel, load public node lists, test live endpoints, or route device traffic. The Connect control explains this limitation rather than pretending to connect.

## Current features

- Android application structure using Kotlin and Jetpack Compose.
- Nine selection profiles: Universal, AI, Social, Video, Gaming, Web, Download, Calls and Smart.
- Ten local GitHub HTTPS source slots, separated from the main server catalogue.
- URL-shape validation for GitHub source links.
- Conservative audit grades: PASS, REVIEW and BLOCK.
- Automatic selection excludes REVIEW and BLOCK candidates.
- Profile-aware scoring based on latency, jitter, packet loss and throughput.
- Unit tests for source URL validation and safe selection policy.
- GitHub Actions workflow for Android unit tests and debug APK assembly.

## Important security notes

A GitHub URL is not proof that a VPN endpoint is safe. A technically valid encrypted tunnel does not prove that its operator is trustworthy. Do not import anonymous public proxy lists automatically and do not commit private keys, credentials or cloud secrets.

The ten source slots currently validate URL shape and save links locally. Fetching, parsing, signature verification, endpoint testing, country lookup and the VPN runtime are not implemented yet. Country labels must be derived from independent geolocation of an actual endpoint, never guessed from a filename.

Read:
- [Security model](docs/SECURITY.md)
- [Source policy](docs/SOURCE_POLICY.md)

## Build

The GitHub Actions workflow uses JDK 17 and Gradle 8.9:

```bash
gradle testDebugUnitTest assembleDebug
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk` after a successful build.

## Planned before real use

1. Integrate a maintained Android-compatible tunnel engine and verify its license.
2. Implement safe import and parsing for explicitly authorized configurations.
3. Add signed-source snapshots, bounded downloads, integrity checks and country geolocation.
4. Add real endpoint health checks and profile-specific measurements.
5. Implement Android VPN permission flow, DNS handling, IPv4/IPv6 routing, reconnect and fail-closed behavior.
6. Conduct device testing and an independent security review.

Never describe the project as production-secure until these steps are implemented and tested.
