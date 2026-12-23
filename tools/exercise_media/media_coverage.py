"""Checks the exercise media index and writes the coverage manifest.

    python tools/exercise_media/media_coverage.py            check, then write the manifest
    python tools/exercise_media/media_coverage.py --check    check only (exit 1 on a problem)

The check reports: index entries for exercises that are not in the catalog, files that do
not exist, a catalog exercise without an entry or without a row in exercise_pictures.csv, two
exercises sharing one clip, a clip that does not decode or has no motion, missing credit or
licence, unknown clip types, and "verified" entries without a provider. One picture instead
of two is fine where exercise_pictures.csv says "first" or "second".

The manifest (tools/exercise_media/coverage_manifest.csv) has one row per catalog exercise: the
stable LiftLogic id, the exact variant (equipment, setup, grip, side, movement pattern),
what media exists, its origin and licence, and whether a qualified person verified it.
The summary counts only verified exact-variant moving demonstrations as covered.

"""
import csv
import json
import os
import re
import sys

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
MODEL = os.path.join(ROOT, 'app', 'src', 'main', 'java', 'com', 'liftlogic', 'app', 'core', 'model')
MEDIA = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'exercise_media')
OUT = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from variants import CANDIDATES, PILOT, VARIANTS  # noqa: E402

CLIP_TYPES = {'gif', 'webp', 'mp4'}


def catalog():
    text = open(os.path.join(MODEL, 'ExerciseCatalog.java'), encoding='utf-8').read()
    found = {}
    for kind, eid, name, equipment in re.findall(
            r'\b(barbell|loaded|body)\("([a-z_]+)", "([^"]+)"(?:, ([A-Z_]+))?', text):
        found[eid] = {'name': name, 'equipment': 'BARBELL' if kind == 'barbell' else equipment}
    library = open(os.path.join(MODEL, 'ExerciseLibrary.java'), encoding='utf-8').read()
    for eid, pattern, rest in re.findall(r'add\("([a-z_]+)", ([A-Z_]+), [A-Z_]+(, true)?\)', library):
        if eid in found:
            found[eid]['pattern'] = pattern
            found[eid]['unilateral'] = bool(rest)
    return found


def picture_table():
    with open(os.path.join(HERE, 'exercise_pictures.csv'), encoding='utf-8') as f:
        return {row['exercise_id']: row for row in csv.DictReader(f)}


def check(exercises):
    problems = []
    table = picture_table()
    problems += [eid + ': no row in exercise_pictures.csv' for eid in exercises if eid not in table]
    with open(os.path.join(MEDIA, 'index.json'), encoding='utf-8') as f:
        items = json.load(f)['items']
    seen_ids, seen_clips = set(), {}
    for item in items:
        eid = item.get('exerciseId')
        where = eid or '(no exerciseId)'
        if eid not in exercises:
            problems.append(where + ': not in the catalog')
        if eid in seen_ids:
            problems.append(where + ': listed twice')
        seen_ids.add(eid)
        for key in ('poster', 'start', 'finish', 'clip'):
            name = item.get(key)
            if name and not os.path.exists(os.path.join(MEDIA, name)):
                problems.append('%s: %s file %s does not exist' % (where, key, name))
        pair = table.get(eid, {}).get('show') == 'both'
        if not item.get('start') or pair != bool(item.get('finish')):
            problems.append(where + ': the pictures do not match the "show" column of exercise_pictures.csv')
        if not item.get('license'):
            problems.append(where + ': no licence')
        if not item.get('source'):
            problems.append(where + ': no credit (source)')
        clip = item.get('clip')
        if clip:
            if clip in seen_clips:
                problems.append('%s: clip %s is already used by %s' % (where, clip, seen_clips[clip]))
            seen_clips[clip] = eid
            kind = (item.get('clipType') or clip.rsplit('.', 1)[-1]).lower()
            if kind not in CLIP_TYPES:
                problems.append('%s: unknown clip type %s' % (where, kind))
            path = os.path.join(MEDIA, clip)
            if kind in ('gif', 'webp') and os.path.exists(path):
                try:
                    with Image.open(path) as image:
                        frames = getattr(image, 'n_frames', 1)
                        if frames < 2:
                            problems.append(where + ': clip has one frame, it does not move')
                except Exception as error:  # noqa: BLE001 - any decode failure is the finding
                    problems.append('%s: clip does not decode (%s)' % (where, error))
        if item.get('verified') and not item.get('provider'):
            problems.append(where + ': verified without a provider')
    problems += [eid + ': no pictures' for eid in exercises if eid not in seen_ids]
    return items, problems


def manifest(exercises, items):
    by_id = {item['exerciseId']: item for item in items}
    os.makedirs(OUT, exist_ok=True)
    rows = []
    for eid, data in exercises.items():
        setup, grip, side, ambiguity = VARIANTS.get(eid, ('', '', '', 'variant not described yet'))
        item = by_id.get(eid, {})
        if item.get('clip') and item.get('verified'):
            status = 'verified moving demo'
        elif item.get('clip'):
            status = 'moving loop, not verified'
        elif item.get('start'):
            status = 'pictures'
        else:
            status = 'missing'
        rows.append({
            'exercise_id': eid, 'name': data['name'], 'equipment': data['equipment'],
            'movement_pattern': data.get('pattern', ''), 'setup': setup, 'grip': grip, 'side': side,
            'ambiguity': ambiguity, 'pilot_rank': PILOT.index(eid) + 1 if eid in PILOT else '',
            'media_status': status, 'clip': item.get('clip', ''), 'clip_type': item.get('clipType', ''),
            'clip_bytes': item.get('clipBytes', ''), 'stills': 'yes' if item.get('start') else '',
            'provider': item.get('provider', ''), 'provider_asset_id': item.get('providerAssetId') or '',
            'version': item.get('version', ''), 'origin': item.get('origin', ''),
            'license': item.get('license', ''), 'credit': item.get('clipSource') or item.get('source', ''),
            'verified': 'yes' if item.get('verified') else 'no', 'supplier_candidate': CANDIDATES.get(eid, ''),
        })
    path = os.path.join(OUT, 'coverage_manifest.csv')
    with open(path, 'w', encoding='utf-8', newline='') as f:
        writer = csv.DictWriter(f, fieldnames=list(rows[0].keys()))
        writer.writeheader()
        writer.writerows(rows)
    return rows, path


def main():
    exercises = catalog()
    missing_variants = sorted(set(exercises) - set(VARIANTS))
    items, problems = check(exercises)
    problems += ['%s: no variant description in variants.py' % eid for eid in missing_variants]
    problems += ['%s: pilot entry is not in the catalog' % eid for eid in PILOT if eid not in exercises]
    for problem in problems:
        print('PROBLEM', problem)
    if '--check' in sys.argv:
        print('%d problems in %d index entries' % (len(problems), len(items)))
        sys.exit(1 if problems else 0)
    rows, path = manifest(exercises, items)
    count = {}
    for row in rows:
        count[row['media_status']] = count.get(row['media_status'], 0) + 1
    total = len(rows)
    target = -(-total * 8 // 10)
    print('catalog:', total, 'exercises')
    for status in ('verified moving demo', 'moving loop, not verified', 'pictures', 'missing'):
        print('  %-28s %d' % (status, count.get(status, 0)))
    print('80 %% target: %d verified moving demos; have %d' % (target, count.get('verified moving demo', 0)))
    print('ambiguous variants:', sum(1 for row in rows if row['ambiguity']))
    print('written', os.path.relpath(path, ROOT))
    sys.exit(1 if problems else 0)


if __name__ == '__main__':
    main()
