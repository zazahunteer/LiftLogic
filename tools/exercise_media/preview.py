"""Writes one HTML page with both pictures, the name and the app's steps of every exercise.

    python tools/exercise_media/preview.py

Open docs/ux/exercise_pictures.html in a browser and compare each picture with its steps: the
equipment, the grip, the position and the order. The result goes into the "review" column of
exercise_pictures.csv. The page only points at the picture files, it does not contain them.
"""
import csv
import html
import json
import os

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
OUT = os.path.join(ROOT, 'docs', 'ux', 'exercise_pictures.html')
MEDIA = '../../app/src/main/assets/exercise_media/'
STYLE = ('body{background:#111214;color:#F2F0EB;font:14px/1.4 system-ui;margin:16px;display:grid;gap:16px;'
         'grid-template-columns:repeat(auto-fill,minmax(600px,1fr))}article{background:#1C1E22;border-radius:16px;'
         'padding:12px;display:grid;grid-template-columns:170px 170px 1fr;gap:10px}h2{font-size:16px;margin:0;'
         'grid-column:1/-1}img,i{width:170px;height:170px;border-radius:12px;background:#2F343B}ol{margin:0;'
         'padding-left:18px}p{grid-column:1/-1;margin:0;color:#E0BE86}figure{margin:0}figcaption{color:#969BA3}')


def main():
    with open(os.path.join(ROOT, 'app', 'src', 'main', 'res', 'raw', 'exercises.json'), encoding='utf-8') as file:
        texts = json.load(file)
    cards = []
    with open(os.path.join(HERE, 'exercise_pictures.csv'), encoding='utf-8') as file:
        for row in csv.DictReader(file):
            text = texts[row['exercise_id']]
            phases = text.get('steps', [])
            steps = ['%s: %s' % pair for pair in zip(phases[::2], phases[1::2])] + text.get('cues', [])
            words = {'both': ['Start', row['position']], 'first': ['Start'], 'second': [row['position']]}[row['show']]
            pictures = ''.join('<figure><img src="%s%s_%d.webp" alt=""><figcaption>%d. %s</figcaption></figure>'
                               % (MEDIA, row['exercise_id'], n, n, word) for n, word in enumerate(words, 1))
            review = '<p>%s</p>' % html.escape(row['review']) if row['review'] else ''
            cards.append('<article><h2>%s</h2>%s%s<ol>%s</ol>%s</article>' % (
                html.escape(row['name']), pictures, '<span></span>' if len(words) == 1 else '',
                ''.join('<li>%s</li>' % html.escape(step) for step in steps), review))
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, 'w', encoding='utf-8', newline='\n') as file:
        file.write('<!DOCTYPE html>\n<html lang="en"><meta charset="utf-8"><title>Exercise pictures</title><style>%s</style>\n%s\n</html>\n'
                   % (STYLE, '\n'.join(cards)))
    print(len(cards), 'exercises in', os.path.relpath(OUT, ROOT))


if __name__ == '__main__':
    main()
