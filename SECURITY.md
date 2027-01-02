# Security

## Report a problem

Please do not open a public issue. Use [private vulnerability reporting](https://github.com/Anshuman115/minwise/security/advisories/new) and say:

- the version, and whether it is Android or Chrome
- what an attacker needs, and what they get
- the steps to see it

Fixes go into the next release. Only the [latest release](https://github.com/Anshuman115/minwise/releases/latest) gets them.

## What counts

- A website, another app or an imported backup gets the AI key, your goals, notes or history.
- The key or a chat goes to an address you did not enter.
- A website runs code through the extension, or gives itself a pass.

A way around your own rules is not a security problem. You can always turn Minwise off. If a feed gets through, [open an issue](https://github.com/Anshuman115/minwise/issues).

## Check a download

Each release has `SHA256SUMS.txt`. Put it beside the file you downloaded and run:

```sh
shasum -a 256 --check --ignore-missing SHA256SUMS.txt
```

The APK is signed with this certificate. Android refuses an update signed with any other.

```sh
apksigner verify --print-certs Minwise-x.y.z.apk
# SHA-256 c5b55a7b22302c62884bbf20c6f1e9dc4eee3c0c3a0001422eee669572d809d8
```
