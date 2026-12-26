#!/usr/bin/env python3
# python3 check.py KTracker.jar
# looks for classes and methods in the JAR that the phone doesn't have (emulators run on a normal
# Java, so they don't notice)
import struct, sys, zipfile


def parse(b):
    n = struct.unpack('>H', b[8:10])[0]
    pool, i, p = [None] * n, 1, 10
    while i < n:
        t = b[p]
        if t == 1:
            size = struct.unpack('>H', b[p + 1:p + 3])[0]
            pool[i] = b[p + 3:p + 3 + size].decode('utf-8', 'replace')
            p += 3 + size
        elif t in (3, 4):
            p += 5
        elif t in (5, 6):
            p += 9
            i += 1
        elif t in (7, 8):
            pool[i] = (t, struct.unpack('>H', b[p + 1:p + 3])[0])
            p += 3
        else:
            pool[i] = (t,) + struct.unpack('>HH', b[p + 1:p + 5])
            p += 5
        i += 1

    def cls(k):
        return pool[pool[k][1]] if k else None

    _, this, sup, count = struct.unpack('>HHHH', b[p:p + 8])
    p += 8
    parents = [cls(sup)] if sup else []
    for _ in range(count):
        parents.append(cls(struct.unpack('>H', b[p:p + 2])[0]))
        p += 2
    members = set()
    for _ in range(2):
        count = struct.unpack('>H', b[p:p + 2])[0]
        p += 2
        for _ in range(count):
            _, name, desc, attrs = struct.unpack('>HHHH', b[p:p + 8])
            p += 8
            members.add((pool[name], pool[desc]))
            for _ in range(attrs):
                p += 6 + struct.unpack('>I', b[p + 2:p + 6])[0]
    refs = []
    for e in pool:
        if isinstance(e, tuple) and e[0] in (9, 10, 11):
            _, name, desc = pool[e[2]]
            refs.append((cls(e[1]), (pool[name], pool[desc])))
    uses = [pool[e[1]] for e in pool if isinstance(e, tuple) and e[0] == 7]
    return cls(this), parents, members, refs, uses


def load(path):
    z = zipfile.ZipFile(path)
    return {c[0]: c for c in (parse(z.read(n)) for n in z.namelist() if n.endswith('.class'))}


def has(classes, name, member):
    if name not in classes:
        return False
    _, parents, members, _, _ = classes[name]
    return member in members or any(has(classes, p, member) for p in parents)


app = load(sys.argv[1])
every = dict(load('lib/api.jar'), **app)
bad = set()
for name, _, _, refs, uses in app.values():
    for u in uses:
        u = u.lstrip('[')
        if u.startswith('L') and u.endswith(';'):
            u = u[1:-1]
        if len(u) > 1 and u not in every:
            bad.add('%s: %s' % (name, u))
    for c, member in refs:
        if c.startswith('['):
            c = 'java/lang/Object'
        if c in every and not has(every, c, member) and not has(every, 'java/lang/Object', member):
            bad.add('%s: %s.%s%s' % ((name, c) + member))
for line in sorted(bad):
    print('not on the phone:', line)
sys.exit(1 if bad else 0)
