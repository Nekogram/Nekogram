#!/usr/bin/env python3
"""Replaces the old names of TL methods (TLRPC.TL_messages_getHistory) with the generated classes (TLMethod_messages_getHistory).

The same for constructors: TL_update.TL_updateNewMessage -> TLGen_Update_updateNewMessage, and for the ones that became constants
of an enum: `x instanceof TLRPC.TL_baseThemeDay` -> `x == TLGen_BaseTheme.baseThemeDay`, `new TLRPC.TL_baseThemeDay()` -> `TLGen_BaseTheme.baseThemeDay`.
A Bool comes only as a response, a TLObject: `res instanceof TLRPC.TL_boolTrue` -> `TLGen_Bool.boolTrue.is(res)`.

Run it from the root of the repository on a branch where the old names are still used:

    python3 Tools/tl_method_names.py [--check]

It rewrites the mentions with the outer class, adds the import of org.telegram.tlgen and removes the imports that became
unused. Mentions without the outer class are only listed. With --check nothing is written.
"""
import os
import re
import subprocess
import sys

NAMES = 'Tools/old_method_names.txt'
IMPORT = 'import org.telegram.tlgen.*;'
RESPONSE_ENUM = 'TLGen_Bool.'
RESPONSE_IMPORT = 'import org.telegram.tgnet.TLEnumObject;'


def load():
    pairs = (l.split() for l in open(NAMES, encoding='utf-8') if l.strip() and not l.startswith('#'))
    return {old: new for old, new in pairs}


def add_import(lines, name=IMPORT):
    if name in lines:
        return
    imports = [i for i, l in enumerate(lines) if l.startswith('import ') and not l.startswith('import static ')]
    before = [i for i in imports if lines[i] < name]
    if before and imports:
        tgnet = [i for i in imports if lines[i].startswith('import org.telegram.tgnet.')]
        at = (tgnet or before)[-1] + 1
    elif imports:
        at = imports[0]
    else:
        at = next(i for i, l in enumerate(lines) if l.startswith('package ')) + 1
        lines.insert(at, '')
        at += 1
    lines.insert(at, name)


def drop_unused_imports(lines, outers):
    for outer in outers:
        own = [i for i, l in enumerate(lines) if re.fullmatch(r'import org\.telegram\.tgnet\.(?:tl\.)?' + outer + ';', l)]
        if len(own) == 1:
            rest = '\n'.join(l for l in lines if not re.fullmatch(r'import [\w.]+;', l))
            if not re.search(r'\b' + outer + r'\b', rest):
                del lines[own[0]]


def main():
    check = '--check' in sys.argv
    names = load()
    simple = {old.split('.')[1] for old in names if old.split('.')[1].startswith('TL_')}
    name = r'(?<![\w$.])(?:org\.telegram\.tgnet\.(?:tl\.)?)?(TLRPC|TL_\w+)\.(\w+)\b'
    mention = re.compile(name)
    # a constant of an enum has the class before a dot
    check_type = re.compile(r'\binstanceof\s+' + name)
    check_response = re.compile(r'\b([\w.]+)\s+instanceof\s+' + name)
    create = re.compile(r'\bnew\s+' + name + r'\(\)')
    files = subprocess.run(['git', 'ls-files', '*.java', '*.kt', ':!buildSrc'], capture_output=True, text=True, check=True).stdout.split('\n')
    changed = total = 0
    for path in filter(os.path.isfile, files):
        text = open(path, encoding='utf-8', newline='').read()
        eol = '\r\n' if '\r\n' in text else '\n'
        outers = set()
        count = 0

        def replace(m):
            nonlocal count
            new = names.get(m[1] + '.' + m[2])
            if new is None:
                return m[0]
            count += 1
            outers.add(m[1])
            return new

        def replace_response(m):
            if not names.get(m[2] + '.' + m[3], '').startswith(RESPONSE_ENUM):
                return m[0]
            return mention.sub(replace, m[2] + '.' + m[3]) + '.is(' + m[1] + ')'

        def replace_constant(m):
            new = names.get(m[1] + '.' + m[2], '')
            if '.' not in new:
                return m[0]
            if new.startswith(RESPONSE_ENUM):
                return 'new TLEnumObject<>(' + replace(m) + ')'
            return ('== ' if m[0].startswith('instanceof') else '') + replace(m)

        result = check_response.sub(replace_response, text)
        result = create.sub(replace_constant, check_type.sub(replace_constant, result))
        result = mention.sub(replace, result)
        if count:
            lines = result.split(eol)
            add_import(lines)
            if 'TLEnumObject<' in result:
                add_import(lines, RESPONSE_IMPORT)
            drop_unused_imports(lines, outers)
            if not check:
                open(path, 'w', encoding='utf-8', newline='').write(eol.join(lines))
            changed += 1
            total += count
        for i, line in enumerate(result.split(eol), 1):
            for word in re.findall(r'(?<![\w$.])TL_\w+\b', line):
                if word in simple and f'class {word} ' not in line:
                    print(f'{path}:{i}: {word} without the outer class')
    print(f'{total} mentions in {changed} files' + (' (not written)' if check else ''))


if __name__ == '__main__':
    main()
