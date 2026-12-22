"""Prepares the exercise pictures of LiftLogic from the free RepDB set.

One person, one style and one background for every exercise in the catalog.
Run from the project root:

    git clone --depth 1 https://github.com/RepDB/exercise-dataset ../repdb
    python tools/exercise_media/import_exercise_pictures.py --source ../repdb

Needs Pillow, numpy and scipy. Writes <id>_1.webp and <id>_2.webp, <id>_thumb.webp and muscle_<region>.webp
into app/src/main/assets/exercise_media and rewrites index.json.

Licence: the pictures are "Exercise data by RepDB (repdb.co)", free tier. They may be
used, resized and recoloured inside the app with a visible credit. They may not be
published as a dataset and may not be fed to a generative model.
"""
import argparse
import csv
import json
import os
from concurrent.futures import ProcessPoolExecutor

import numpy as np
from PIL import Image
from scipy import ndimage

HERE = os.path.dirname(os.path.abspath(__file__))
TILE = np.array([47, 52, 59], float)      # #2F343B, light enough for black cables to stay visible
SIZE, THUMB = 512, 144
ACCENT = np.array([140, 190, 235], float)  # a little brighter than the old steel blue, so small icons read well

# MuscleRegion of the app -> picture of the RepDB set
MUSCLES = {
    'CHEST': 'pectoralis-major', 'FRONT_DELTS': 'anterior-deltoid', 'SIDE_DELTS': 'lateral-deltoid',
    'REAR_DELTS': 'posterior-deltoid', 'BICEPS': 'biceps-brachii', 'TRICEPS': 'triceps-brachii',
    'FOREARMS': 'forearm-flexors', 'ABS': 'rectus-abdominis', 'OBLIQUES': 'obliques',
    'UPPER_BACK': 'trapezius', 'LATS': 'latissimus-dorsi', 'LOWER_BACK': 'erector-spinae',
    'GLUTES': 'gluteus-maximus', 'QUADS': 'quadriceps', 'ADDUCTORS': 'adductors',
    'HAMSTRINGS': 'hamstrings', 'CALVES': 'gastrocnemius',
}


def large(mask, smallest):
    """Keeps only connected areas of at least the given size, so shading on a shoe is not touched."""
    labels, count = ndimage.label(mask)
    if count == 0:
        return mask
    sizes = np.bincount(labels.ravel())
    sizes[0] = 0
    return (sizes >= smallest)[labels]


def darken(image, shadow_colour=None):
    """Replaces the pale blue scene with the app's card colour. The person is not changed."""
    a = np.asarray(image.convert('RGB'), float)
    border = np.concatenate([a[:6].reshape(-1, 3), a[-6:].reshape(-1, 3),
                             a[:, :6].reshape(-1, 3), a[:, -6:].reshape(-1, 3)])
    pale = np.median(border[border[:, 0] > 190], axis=0)
    red, blue = a[..., 0], a[..., 2]
    distance = np.abs(a - pale).max(axis=2)
    # White shoes are brighter than the scene and metal is less blue, so both stay as drawn.
    scene = large((distance < 26) & (red < 228) & (blue - red > 20), 140)
    shadow = large((blue - red > 38) & (red > 120) & (red < 206) & ~scene, 260)
    shadow = ndimage.binary_closing(shadow, iterations=2) & (blue - red > 26) & ~scene
    if shadow_colour is not None:
        # A few pictures have an unusual floor shadow. Its colour comes from exercise_pictures.csv.
        same = (np.abs(a - np.array(shadow_colour, float)).max(axis=2) < 15) & ~scene
        same[:int(red.shape[0] * .74)] = False
        same = large(same, 90)
        shadow |= ndimage.binary_dilation(same, iterations=2) & ~scene & (np.abs(a - np.array(shadow_colour, float)).max(axis=2) < 34)
    out = a.copy()
    out[scene] = TILE + (a[scene] - pale) * .25
    out[shadow] = TILE - 9
    # Faint loose marks far from the figure stay as faint as they were in the source.
    labels, count = ndimage.label(~(scene | shadow))
    if count:
        sizes = np.bincount(labels.ravel())
        loose = (sizes < 260)[labels] & (labels > 0) & (red > 205)
        out[loose] = TILE + (a[loose] - pale) * .25
        scene = scene | loose
    # The soft edge between the scene and a dark outline is a mix of both: swap only the scene's
    # part. Bright compression dots along the outline belong to the scene as well.
    changed = scene | shadow
    ring = ndimage.binary_dilation(changed, iterations=3) & ~changed
    edge = ring & (blue - red > 4) & (red < 226)
    dots = ring & (distance < 46) & (red > 176)
    share = np.clip(1 - distance / 190, 0, 1)[..., None]
    out = np.where(edge[..., None], a + share * (TILE - pale), out)
    out = np.where(dots[..., None], TILE + np.minimum(a - pale, 0) * .5, out)
    return Image.fromarray(np.clip(out, 0, 255).astype('uint8'))


def muscle(image):
    """Quiet grey body, working muscle in the app's accent colour. Transparency is kept."""
    a = np.asarray(image.convert('RGBA'), float)
    rgb, alpha = a[..., :3], a[..., 3:]
    warm = np.clip((rgb[..., 0] - rgb[..., 2] - 40) / 120, 0, 1)[..., None]
    light = rgb.max(axis=2, keepdims=True) / 255
    body = rgb * np.array([.50, .52, .56])
    out = body * (1 - warm) + ACCENT * light * warm
    return Image.fromarray(np.concatenate([np.clip(out, 0, 255), alpha], axis=2).astype('uint8'), 'RGBA')


def prepare(job):
    """Writes the pictures of one row of exercise_pictures.csv and returns its entry of index.json."""
    row, flat, source, out = job
    name = row['exercise_id']
    keys = ['peak', 'start'] if row['swap'] == 'yes' else ['start', 'peak']
    if row['show'] == 'first':
        keys = keys[:1]
    elif row['show'] == 'second':
        keys = keys[1:]
    files = []
    hints = [h.split() for h in row['shadow'].split('/')] if row['shadow'] else []
    hints = {h[0]: [int(v) for v in h[1:]] for h in hints}
    for number, key in enumerate(keys, 1):
        picture = darken(Image.open(os.path.join(source, flat[key])), hints.get(key)).resize((SIZE, SIZE), Image.LANCZOS)
        files.append('%s_%d.webp' % (name, number))
        picture.save(os.path.join(out, files[-1]), quality=86, method=6)
    thumb = '%s_thumb.webp' % name
    picture.resize((THUMB, THUMB), Image.LANCZOS).save(os.path.join(out, thumb), quality=84, method=6)
    item = {'exerciseId': name, 'poster': thumb, 'start': files[0], 'provider': 'repdb',
            'providerAssetId': row['picture_id'], 'version': 2, 'origin': 'licensed',
            'license': 'RepDB Free Tier License v1.0', 'source': 'Exercise data by RepDB (repdb.co)',
            'verified': False, 'review': row['review'], 'position': row['position'], 'show': row['show']}
    if len(files) == 2:
        item['finish'] = files[1]
    return item


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--source', required=True)
    parser.add_argument('--out', default=os.path.join('app', 'src', 'main', 'assets', 'exercise_media'))
    options = parser.parse_args()
    data = {e['id']: e for e in json.load(open(os.path.join(options.source, 'exercises.json'), encoding='utf-8'))['exercises']}
    os.makedirs(options.out, exist_ok=True)
    with open(os.path.join(HERE, 'exercise_pictures.csv'), encoding='utf-8') as file:
        jobs = [(row, data[row['picture_id']]['images']['flat'], options.source, options.out) for row in csv.DictReader(file)]
    # A few pictures at a time: one core needs about a minute for all of them.
    with ProcessPoolExecutor(min(4, os.cpu_count() or 1)) as pool:
        items = list(pool.map(prepare, jobs))
    with open(os.path.join(options.out, 'index.json'), 'w', encoding='utf-8', newline='\n') as file:
        json.dump({'items': items}, file, indent=2, ensure_ascii=False)
        file.write('\n')
    for region, picture_id in MUSCLES.items():
        source = os.path.join(options.source, 'images', 'muscles', picture_id + '.webp')
        muscle(Image.open(source)).save(os.path.join(options.out, 'muscle_%s.webp' % region.lower()), lossless=True)
    print(len(items), 'exercises,', sum(1 for i in items if 'finish' in i), 'with two positions')


if __name__ == '__main__':
    main()
