#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Construit l'extension mBlock 5 « Voiture » (voiture_stage.mext).

Usage : python3 build.py
Sortie : dist/voiture_stage.mext  (+ dossier build/voiture_stage/ pour inspection)

Structure du .mext (zip NON compresse, comme les .mext officiels) :
  manifest.json
  index.js            bundle UMD (classe d'extension : getInfo / getHandler)
  imgs/icon.png       icone de l'extension
  imgs/category.svg   icone de categorie (optionnelle)
  res/icon.png        couverture (coverURL)

Le code Arduino (src/Voiture.h et src/Voiture.cpp) est embarque dans index.js
(arduinoSources) et transmis par mBlock au middleware Arduino lors du
televersement, qui l'ecrit dans le dossier du sketch puis compile.
"""
import hashlib
import json
import os
import shutil
import sys
import zipfile

ROOT = os.path.dirname(os.path.abspath(__file__))
ID = 'voiture_stage'
VERSION = '2.1.2'
DIST = os.path.join(ROOT, 'dist')
BUILD = os.path.join(ROOT, 'build', ID)

LANGS_ALL = ['zh', 'en', 'de', 'es', 'fr', 'id', 'ja', 'ja-jph', 'ko', 'pl', 'uk',
             'zh-hant', 'nl', 'it', 'hr', 'ru', 'pt', 'fi', 'tr', 'tk', 'fa']
NAME_FR = 'Voiture'
NAME_EN = 'Car (Voiture)'
DESC_FR = ("Blocs pour piloter la voiture du stage : 8 directions du joystick (haut, bas, gauche, droite "
           "et diagonales), relâchement, moteurs gauche / droit (puissance de -255 à 255), phare "
           "(LED D13) et vitesse estimée en m/s renvoyée à l'application.")
DESC_EN = ("Blocks to drive the stage car: 8 joystick directions (up, down, left, right and diagonals), "
           "release, left / right motors (power from -255 to 255), headlight (LED D13) and estimated speed in m/s sent to the app.")


def read(path, binary=False):
    mode = 'rb' if binary else 'r'
    kw = {} if binary else {'encoding': 'utf-8'}
    with open(os.path.join(ROOT, path), mode, **kw) as fh:
        return fh.read()


def make_manifest():
    name = {lang: NAME_FR for lang in LANGS_ALL}
    name['en'] = NAME_EN
    desc = {lang: DESC_FR for lang in LANGS_ALL}
    desc['en'] = DESC_EN
    return {
        'id': ID,
        'iconURL': ID + '/imgs/icon.png',
        'coverURL': './res/icon.png',
        'name': name,
        'description': desc,
        'fromScratch3': False,
        'targets': ['arduino_uno'],
        'main': ID + '/index.js',
        'codeTypes': ['arduinoc'],
        'device': False,
        'sortId': 999,
        'version': VERSION,
        'extApiVersion': ['1.0.1', '1.0.3', '1.0.4', '1.0.5', '1.0.6'],
        'platform': ['mblockpc', 'mblockweb'],
        'homepage': '',
        'feature': []
    }


def build():
    header = read('runtime/Voiture.h')
    cpp = read('runtime/Voiture.cpp')
    sources = [
        {'filename': 'src/Voiture.h', 'code': header},
        {'filename': 'src/Voiture.cpp', 'code': cpp},
    ]
    bundle = read('js/voiture_bundle.js')
    if '__SOURCES_JSON__' not in bundle:
        raise SystemExit('placeholder __SOURCES_JSON__ introuvable dans js/voiture_bundle.js')
    bundle = bundle.replace('__SOURCES_JSON__', json.dumps(sources, ensure_ascii=False), 1)

    if os.path.isdir(BUILD):
        shutil.rmtree(BUILD)
    os.makedirs(os.path.join(BUILD, 'imgs'))
    os.makedirs(os.path.join(BUILD, 'res'))

    manifest = make_manifest()
    manifest_txt = json.dumps(manifest, ensure_ascii=False, indent=4) + '\n'
    with open(os.path.join(BUILD, 'manifest.json'), 'w', encoding='utf-8') as fh:
        fh.write(manifest_txt)
    # copie synchronisee a la racine des sources (inspection / versionnement)
    with open(os.path.join(ROOT, 'manifest.json'), 'w', encoding='utf-8') as fh:
        fh.write(manifest_txt)
    with open(os.path.join(BUILD, 'index.js'), 'w', encoding='utf-8') as fh:
        fh.write(bundle)
    shutil.copyfile(os.path.join(ROOT, 'icons', 'icon.png'), os.path.join(BUILD, 'imgs', 'icon.png'))
    shutil.copyfile(os.path.join(ROOT, 'icons', 'icon.png'), os.path.join(BUILD, 'res', 'icon.png'))
    shutil.copyfile(os.path.join(ROOT, 'icons', 'category.svg'), os.path.join(BUILD, 'imgs', 'category.svg'))

    os.makedirs(DIST, exist_ok=True)
    mext_path = os.path.join(DIST, ID + '.mext')
    files = []
    for base, _dirs, names in os.walk(BUILD):
        for n in names:
            full = os.path.join(base, n)
            files.append((full, os.path.relpath(full, BUILD).replace(os.sep, '/')))
    files.sort(key=lambda x: x[1])

    # ZIP_STORED (sans compression) : les .mext officiels sont stockes ainsi.
    with zipfile.ZipFile(mext_path, 'w', zipfile.ZIP_STORED) as zf:
        # entrees de dossiers (comme dans les .mext officiels)
        for d in ('imgs/', 'res/'):
            di = zipfile.ZipInfo(d, date_time=(2026, 12, 16, 12, 0, 0))
            di.compress_type = zipfile.ZIP_STORED
            di.external_attr = (0o40755 << 16) | 0x10
            zf.writestr(di, b'')
        for full, arc in files:
            info = zipfile.ZipInfo(arc, date_time=(2026, 12, 16, 12, 0, 0))
            info.compress_type = zipfile.ZIP_STORED
            info.external_attr = 0o644 << 16
            with open(full, 'rb') as fh:
                zf.writestr(info, fh.read())

    # copie lisible des sources dans dist/ pour inspection / import manuel
    print('Extension :', ID, 'v' + VERSION)
    print('Sortie    :', mext_path)
    with open(mext_path, 'rb') as fh:
        data = fh.read()
    print('Taille    : %d octets' % len(data))
    print('SHA-256   :', hashlib.sha256(data).hexdigest())
    with zipfile.ZipFile(mext_path) as zf:
        for info in zf.infolist():
            print('  %-28s %8d octets  (methode %d)' % (info.filename, info.file_size, info.compress_type))


if __name__ == '__main__':
    build()
