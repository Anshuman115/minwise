#!/bin/sh
# Prints the release notes of a version: its section of CHANGELOG.md, then how to install it.
set -eu
version=$1
changes=$(awk -v version="$version" '/^## / { on = $2 == version; next } on' "$(dirname "$0")/../CHANGELOG.md")
if [ -z "$changes" ]; then
  echo "::error::CHANGELOG.md has no section for $version" >&2
  exit 1
fi
cat <<EOF
$changes

## Install

**Android 9 or newer:** download \`Minwise-$version.apk\` and open it. It installs over older versions, and your rules, history and settings stay. If Android greys out the accessibility switch, open App info for Minwise and allow restricted settings from the menu in the corner.

**Chrome 123 or newer:** download \`Minwise-chrome-$version.zip\` and unpack it. The first time, open \`chrome://extensions\`, turn on Developer mode and choose Load unpacked. To update, replace the files in the folder you chose, reload Minwise on \`chrome://extensions\` and refresh your open tabs.

\`SHA256SUMS.txt\` has the checksums. The APK is signed with this certificate, SHA-256:

\`\`\`
c5b55a7b22302c62884bbf20c6f1e9dc4eee3c0c3a0001422eee669572d809d8
\`\`\`
EOF
