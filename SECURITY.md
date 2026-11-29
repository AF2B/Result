# Security policy

## Supported versions

Only the latest released version receives security fixes. Versions are whole numbers (v1, v2, v3), and the latest one is shown on [Maven Central](https://central.sonatype.com/artifact/io.github.af2b/result).

## Reporting a vulnerability

Do not open a public issue, pull request or discussion for a vulnerability.

Report it privately through [GitHub private vulnerability reporting](https://github.com/AF2B/Result/security/advisories/new) (**Security > Report a vulnerability** on the repository page). Include:

- the affected version and artifact (`result`, `result-jackson`, `result-jackson3` or `result-assertj`);
- a minimal example that reproduces the problem;
- the impact you expect, such as a crash, wrong data or a denial of service.

## What happens next

1. You get an answer within 7 days that confirms the report was received.
2. Within 30 days the report is assessed, and you are told whether it is accepted as a vulnerability.
3. An accepted vulnerability is fixed in a new version. A GitHub security advisory, with a CVE when one applies, is published with the fix, and the reporter is credited unless they ask otherwise.
4. The details stay private until the fixed version is on Maven Central. Coordinated disclosure normally happens within 90 days of the report.

## Verifying a release

Every release on Maven Central is signed with GPG, and the GitHub release carries the signatures, the CycloneDX SBOMs and the build provenance. Check a jar with:

```sh
gh attestation verify result-N.jar --repo AF2B/Result
```
