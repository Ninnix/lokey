#!/usr/bin/env python3
"""Check the native runtime and service boundary in a built APK or AAB."""
import argparse
import zipfile

parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('flavor',choices=['play','githubFull'])
parser.add_argument('artifact')
args=parser.parse_args()
full=args.flavor=='githubFull'

def check(name,present):
    if present!=full:
        raise SystemExit(f'{args.artifact}: {name} {"present" if present else "missing"}')

with zipfile.ZipFile(args.artifact) as package:
    files=package.namelist()
    bundle='base/manifest/AndroidManifest.xml' in files
    runtimes=[name for name in files if '/liblokey' in name and name.endswith('.so')]
    if runtimes!=[('base/' if bundle else '')+'lib/arm64-v8a/liblokey.so']:
        raise SystemExit(f'Expected one Lokey runtime, found {runtimes}')
    manifest=package.read('base/manifest/AndroidManifest.xml' if bundle else 'AndroidManifest.xml')
    for key in ['android.permission.BIND_ACCESSIBILITY_SERVICE','android.accessibilityservice.AccessibilityService',
                'android.accessibilityservice','org.lokey.app.ScreenContextService']:
        check(key,any(key.encode(enc) in manifest for enc in ['utf-8','utf-16le']))
    dex=[name for name in files if name.endswith('.dex')]
    if not dex:
        raise SystemExit('Missing classes')
    check('service class',any(b'Lorg/lokey/app/ScreenContextService;' in package.read(name) for name in dex))
    if not full:
        check('service configuration',any(name.endswith('/screen_context.xml') for name in files))
print(f'{args.artifact}: {args.flavor} single runtime and service boundary verified')
