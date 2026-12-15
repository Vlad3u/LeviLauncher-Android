#!/usr/bin/env python3
"""Prepare the pinned upstream native dependency and audit APK ELF closure."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile

UPSTREAM_SHA256 = '76eb98242bf2f1c80182f1a8ac31de4931d65a42e8bb9ceebf5a7de865ee9f78'
SDK_SHA256 = '3ea9205cbab2074209ca7658187b50b748226657c7b5ba8266e435a1dfee7095'
SDK = 'libdiscord_partner_sdk.so'
ABI = 'arm64-v8a'
ROOT = Path(__file__).resolve().parents[2]
# Public Android NDK system libraries used by the current ARM64 APK.
SYSTEM = frozenset(('libandroid.so', 'libc.so', 'libdl.so', 'libEGL.so',
                    'libGLESv3.so', 'liblog.so', 'libm.so', 'libOpenSLES.so', 'libz.so'))


def sha(data):
    return hashlib.sha256(data).hexdigest()


def prepare(upstream, dest):
    if sha(upstream.read_bytes()) != UPSTREAM_SHA256:
        raise ValueError('Upstream APK SHA-256 mismatch (expected official v1.7.3 release)')
    with zipfile.ZipFile(upstream) as apk:
        binary = apk.read(f'lib/{ABI}/{SDK}')
    if sha(binary) != SDK_SHA256:
        raise ValueError('Unexpected native SDK SHA-256')
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_bytes(binary)
    print(f'Prepared {dest.name}: SHA-256 {SDK_SHA256}')


def elf_info(path):
    header = subprocess.check_output(['readelf', '-h', str(path)], text=True, env={**os.environ, 'LC_ALL': 'C'})
    if not re.search(r'Machine:\s+AArch64\s*$', header, re.M):
        raise ValueError(f'{path.name}: not AArch64')
    dynamic = subprocess.check_output(['readelf', '-d', str(path)], text=True, env={**os.environ, 'LC_ALL': 'C'})
    return set(re.findall(r'\(NEEDED\).*?\[([^\]]+)\]', dynamic))


def audit_discord_bridge(apk):
    # Allow only the exact JNI ABI declaration required for a compatibility test.
    # Presence lifecycle classes and the Java Social SDK remain forbidden.
    bridge = b'Lorg/levimc/launcher/core/discord/DiscordPresenceNative;'
    present = False
    for n in apk.namelist():
        if re.fullmatch(r'classes\d*\.dex', n):
            dex = apk.read(n)
            present |= bridge in dex
            remaining = dex.replace(bridge, b'')
            if b'Lorg/levimc/launcher/core/discord/' in remaining or b'Lcom/discord/socialsdk/' in remaining:
                raise ValueError('Unexpected Discord Java integration in DEX')
    if not present:
        raise ValueError('Missing Discord JNI compatibility declaration')


def audit(path):
    with zipfile.ZipFile(path) as apk, tempfile.TemporaryDirectory() as tmp:
        prefix = f'lib/{ABI}/'
        entries = [n for n in apk.namelist() if n.startswith('lib/') and n.endswith('.so')]
        if not entries or any(not n.startswith(prefix) or '/' in n[len(prefix):] for n in entries):
            raise ValueError('Missing native libraries or unexpected ABI/path')
        names = [n[len(prefix):] for n in entries]
        if len(names) != len(set(names)):
            raise ValueError('Duplicate native library entries')
        if 'libgxcore.so' not in names:
            raise ValueError('Missing libgxcore.so')
        dependencies = {}
        for entry, name in zip(entries, names):
            binary = apk.read(entry)
            p = Path(tmp) / name
            p.write_bytes(binary)
            dependencies[name] = elf_info(p)
        missing = [(name, dep) for name, deps in dependencies.items()
                   for dep in sorted(deps - set(names) - SYSTEM)]
        if missing:
            raise ValueError('Missing ELF DT_NEEDED dependencies: ' + ', '.join(f'{a} -> {b}' for a, b in missing))
        if SDK not in names or sha(apk.read(prefix + SDK)) != SDK_SHA256:
            raise ValueError('Missing or changed pinned Discord native dependency')
        audit_discord_bridge(apk)
        print(f'Native dependency audit PASS: {len(names)} ARM64 libraries, no missing DT_NEEDED dependencies')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest='mode', required=True)
    p = sub.add_parser('prepare')
    p.add_argument('apk', type=Path)
    p.add_argument('--dest', type=Path, default=ROOT / 'app/src/main/jniLibs' / ABI / SDK)
    p = sub.add_parser('audit')
    p.add_argument('apk', type=Path)
    args = parser.parse_args()
    try:
        if args.mode == 'prepare':
            prepare(args.apk, args.dest)
        else:
            audit(args.apk)
    except (OSError, ValueError, KeyError, zipfile.BadZipFile, subprocess.CalledProcessError) as exc:
        parser.exit(1, f'Native dependency check FAILED: {exc}\n')


if __name__ == '__main__':
    main()
