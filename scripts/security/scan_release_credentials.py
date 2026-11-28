#!/usr/bin/env python3
"""Scan reviewable Git files and emit counts only."""

import base64
import json
from pathlib import Path
import re
import subprocess
import sys

CREDENTIAL = re.compile(rb"sb_secret_[A-Za-z0-9_-]{8,}|sbp_[a-fA-F0-9]{40}|"
                        rb"-----BEGIN (?:RSA |EC |OPENSSH |ENCRYPTED )?PRIVATE KEY-----")
JWT = re.compile(rb"\b[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\b")
PRIVATE_SUFFIXES = {".jks", ".keystore", ".p12", ".pem", ".pfx", ".pkcs12", ".key"}


def has_privileged_jwt(data):
    for candidate in JWT.findall(data):
        payload = candidate.split(b".")[1]
        try:
            roles = json.loads(base64.urlsafe_b64decode(payload + b"=" * (-len(payload) % 4)),
                               object_pairs_hook=lambda pairs: dict() if not pairs else pairs)
        except (ValueError, TypeError):
            continue
        if isinstance(roles, list) and any(
            isinstance(pair, tuple) and pair[0] == "role" and pair[1] in ("service_role", "supabase_admin")
            for pair in roles
        ):
            return True
    return False


def scan(paths):
    total = 0
    for raw in paths:
        path = Path(raw)
        if path.suffix.lower() in PRIVATE_SUFFIXES or path.name in {"local.properties", "local.backend.properties"}:
            total += 1
        elif path.is_symlink():
            data = str(path.readlink()).encode()
            total += bool(CREDENTIAL.search(data) or has_privileged_jwt(data))
        elif path.is_file():
            data = path.read_bytes()
            if b"\0" not in data:
                total += bool(CREDENTIAL.search(data) or has_privileged_jwt(data))
    return total


def main():
    try:
        raw = subprocess.check_output(["git", "ls-files", "-z", "--cached", "--others", "--exclude-standard"],
                                      stderr=subprocess.DEVNULL)
        paths = {entry.decode("utf-8", "surrogateescape") for entry in raw.split(b"\0") if entry}
        count = scan(paths)
    except (OSError, subprocess.CalledProcessError):
        print("Credential scan could not complete", file=sys.stderr)
        return 2
    if count:
        print(f"Credential scan rejected {count} file(s). Match content suppressed.", file=sys.stderr)
        return 1
    print("Credential scan passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
