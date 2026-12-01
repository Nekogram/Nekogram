#!/usr/bin/env python3
"""Builds the voip device tests against the app's last arm64 native build and runs them
on a connected device or emulator over adb.

    python3 TMessagesProj/jni/voip/tests/device/run.py [--serial emulator-5554] [--build-only] [--captured <dir>]

Build the app for arm64-v8a first (its .cxx tree has the static libraries and the
compile commands this reuses). The tests are compiled with the exact flags the app
compiles broadcast/BroadcastAudioCore.cpp with; fixtures come from make_fixtures.py.
--captured adds parts saved from a live broadcast (<timestampMs>_<videoChannel>_<videoQuality>.part)
for BroadcastCapturedPartsTest; they stay out of the repository.
"""

import argparse
import glob
import json
import os
import shlex
import shutil
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
VOIP = os.path.normpath(os.path.join(HERE, '..', '..'))
JNI = os.path.normpath(os.path.join(VOIP, '..'))
PROJECT = os.path.normpath(os.path.join(JNI, '..'))
SOURCES = ['DeviceTestMain.cpp', 'BroadcastAudioCoreTest.cpp', 'BroadcastDecoderTest.cpp', 'BroadcastCapturedPartsTest.cpp']
REMOTE = '/data/local/tmp/voip-device-tests'


def latest_build_dir():
    candidates = glob.glob(os.path.join(PROJECT, '.cxx', '*', '*', 'arm64-v8a'))
    candidates = [d for d in candidates if os.path.exists(os.path.join(d, 'libvoipandroid.a'))]
    if not candidates:
        sys.exit('no arm64-v8a native build with libvoipandroid.a under TMessagesProj/.cxx: build the app first')
    return max(candidates, key=lambda d: os.path.getmtime(os.path.join(d, 'libvoipandroid.a')))


def reference_command(build_dir):
    with open(os.path.join(build_dir, 'compile_commands.json')) as f:
        commands = json.load(f)
    for entry in commands:
        if entry['file'].endswith(os.path.join('voip', 'broadcast', 'BroadcastAudioCore.cpp')):
            return entry
    sys.exit('BroadcastAudioCore.cpp is not in compile_commands.json')


def compile_flags(entry):
    args = shlex.split(entry['command'])
    compiler = args[0]
    flags = []
    skip = False
    for arg in args[1:]:
        if skip:
            skip = False
            continue
        if arg in ('-o', '-c'):
            skip = True
            continue
        flags.append(arg)
    return compiler, flags, entry['directory']


def run(args, **kwargs):
    print('+', ' '.join(args[:6]), '...' if len(args) > 6 else '', flush=True)
    subprocess.run(args, check=True, **kwargs)


def build(out):
    build_dir = latest_build_dir()
    print('native build:', build_dir)
    compiler, flags, directory = compile_flags(reference_command(build_dir))
    includes = ['-I' + os.path.join(VOIP, 'tests', 'common'), '-I' + HERE, '-I' + os.path.join(VOIP, 'broadcast')]
    objects = []
    for source in SOURCES:
        obj = os.path.join(out, source + '.o')
        run([compiler] + flags + includes + ['-Wno-unused-parameter', '-c', os.path.join(HERE, source), '-o', obj], cwd=directory)
        objects.append(obj)
    archives = sorted(glob.glob(os.path.join(build_dir, '**', '*.a'), recursive=True))
    archives += sorted(glob.glob(os.path.join(JNI, 'prebuild', 'lib', 'arm64-v8a', '*.a')))
    target = [f for f in flags if f.startswith('--target=') or f.startswith('--sysroot=')]
    binary = os.path.join(out, 'voip_device_tests')
    run([compiler] + target + objects + ['-Wl,--start-group'] + archives + ['-Wl,--end-group',
        '-static-libstdc++', '-Wl,-z,max-page-size=16384', '-llog', '-lz', '-lm', '-ldl', '-landroid', '-lOpenSLES', '-lEGL', '-lGLESv2', '-lmediandk',
        '-o', binary], cwd=directory)
    return binary


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--serial', default=os.environ.get('ANDROID_SERIAL'))
    parser.add_argument('--build-only', action='store_true')
    parser.add_argument('--captured', help='a directory of parts saved from a live broadcast')
    parser.add_argument('--out', default=os.path.join(os.environ.get('TMPDIR', '/tmp'), 'voip-device-tests'))
    options = parser.parse_args()

    os.makedirs(options.out, exist_ok=True)
    binary = build(options.out)
    fixtures = os.path.join(options.out, 'fixtures')
    shutil.rmtree(fixtures, ignore_errors=True)
    run([sys.executable, os.path.join(HERE, 'make_fixtures.py'), fixtures])
    if options.captured:
        shutil.copytree(options.captured, os.path.join(fixtures, 'captured'))
    if options.build_only:
        return

    adb = shutil.which('adb') or os.path.expanduser('~/Library/Android/sdk/platform-tools/adb')
    target = [adb] + (['-s', options.serial] if options.serial else [])
    run(target + ['shell', 'rm', '-rf', REMOTE])
    run(target + ['shell', 'mkdir', '-p', REMOTE])
    run(target + ['push', binary, REMOTE + '/'], stdout=subprocess.DEVNULL)
    run(target + ['push', fixtures, REMOTE + '/'], stdout=subprocess.DEVNULL)
    result = subprocess.run(target + ['shell', f'cd {REMOTE} && chmod 755 voip_device_tests && ./voip_device_tests fixtures; echo "exit $?"'],
                            capture_output=True, text=True)
    sys.stdout.write(result.stdout)
    sys.stderr.write(result.stderr)
    lines = result.stdout.strip().splitlines()
    sys.exit(0 if lines and lines[-1] == 'exit 0' else 1)


if __name__ == '__main__':
    main()
