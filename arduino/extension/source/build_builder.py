#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Construit un paquet .mext IMPORTABLE dans mBlock 5 Extension Builder.

Le .mext produit par build.py est un paquet « client » (manifest.json + index.js
compile + images) : il se glisse dans mBlock 5 PC, mais Extension Builder refuse
de l'importer (« data import is not supported in this package ») car il lui
manque les sources du projet (data.bak/*.json et src/*).

Ce script reconstruit le projet Extension Builder correspondant a l'extension
« Voiture » v2.1.2 :
  - data.bak/ext.json, categroy.json, block.json, translate.json, facepanel.json
  - src/... (blocs, langues, generateur, sources Arduino, handler)
  - manifest.json, index.js, imgs/, res/, i18n/

Usage : python3 build_builder.py
Sortie : ../voiture_stage_builder.mext (dans arduino/extension/, versionne).
Le dossier de travail build_builder/ est ignore par git (source/.gitignore).
"""
import json
import os
import shutil
import time
import zipfile

ROOT = os.path.dirname(os.path.abspath(__file__))
BUILD = os.path.join(ROOT, 'build_builder', 'voiture_stage')
OUT = os.path.join(os.path.dirname(ROOT), 'voiture_stage_builder.mext')

ID = 'voiture_stage'
VERSION = '2.1.2'
EID = '990001'
CID = '990002'
NOW = 1798000000
UID = 1

LANGS = ['zh', 'en', 'de', 'es', 'fr', 'id', 'ja', 'ja-jph', 'ko', 'pl', 'uk',
         'zh-hant', 'nl', 'it', 'hr', 'ru', 'pt', 'fi', 'tr', 'tk', 'fa']

NAME = {lang: 'Voiture' for lang in LANGS}
NAME['en'] = 'Car (Voiture)'
DESC_FR = ("Blocs pour piloter la voiture du stage : 8 directions du joystick (haut, bas, gauche, droite "
           "et diagonales), relâchement, moteurs gauche / droit (puissance de -255 à 255), phare "
           "(LED D13) et vitesse estimée en m/s renvoyée à l'application.")
DESC_EN = ("Blocks to drive the stage car: 8 joystick directions (up, down, left, right and diagonals), "
           "release, left / right motors (power from -255 to 255), headlight (LED D13) and estimated speed in m/s sent to the app.")
DESC = {lang: DESC_FR for lang in LANGS}
DESC['en'] = DESC_EN

TRANSLATIONS = {
    'fr': {
        'voiture_stage': 'Voiture',
        'extensionName': 'Voiture',
        'extensionDescription': 'Blocs pour piloter la voiture : 8 directions du joystick, moteurs gauche / droit, phare et vitesse estimée renvoyée à l’application.',
        'cate_voiture': 'Voiture',
        'BLOCK_HAUT_APPUYE': 'quand le bouton haut est appuyé',
        'BLOCK_BAS_APPUYE': 'quand le bouton bas est appuyé',
        'BLOCK_GAUCHE_APPUYE': 'quand le bouton gauche est appuyé',
        'BLOCK_DROITE_APPUYE': 'quand le bouton droite est appuyé',
        'BLOCK_HAUT_GAUCHE_APPUYE': 'quand les boutons haut + gauche sont appuyés',
        'BLOCK_HAUT_DROITE_APPUYE': 'quand les boutons haut + droite sont appuyés',
        'BLOCK_BAS_GAUCHE_APPUYE': 'quand les boutons bas + gauche sont appuyés',
        'BLOCK_BAS_DROITE_APPUYE': 'quand les boutons bas + droite sont appuyés',
        'BLOCK_RELACHE': 'quand le bouton est relâché',
        'BLOCK_PHARE_APPUYE': 'quand le bouton phare est appuyé',
        'BLOCK_MOTEUR_GAUCHE': 'moteur gauche : puissance [PUISSANCE]',
        'BLOCK_MOTEUR_DROIT': 'moteur droit : puissance [PUISSANCE]',
        'BLOCK_ARRETER': 'arrêter les moteurs',
        'BLOCK_ALLUMER_PHARE': 'allumer le phare',
        'BLOCK_ETEINDRE_PHARE': 'éteindre le phare',
        'BLOCK_INVERSER_PHARE': 'inverser le phare (allumé ↔ éteint)',
    },
    'en': {
        'voiture_stage': 'Voiture',
        'extensionName': 'Voiture',
        'extensionDescription': 'Blocks to drive the car: 8 joystick directions, left / right motors, headlight and estimated speed sent back to the app.',
        'cate_voiture': 'Voiture',
        'BLOCK_HAUT_APPUYE': 'when the up button is pressed',
        'BLOCK_BAS_APPUYE': 'when the down button is pressed',
        'BLOCK_GAUCHE_APPUYE': 'when the left button is pressed',
        'BLOCK_DROITE_APPUYE': 'when the right button is pressed',
        'BLOCK_HAUT_GAUCHE_APPUYE': 'when the up + left buttons are pressed',
        'BLOCK_HAUT_DROITE_APPUYE': 'when the up + right buttons are pressed',
        'BLOCK_BAS_GAUCHE_APPUYE': 'when the down + left buttons are pressed',
        'BLOCK_BAS_DROITE_APPUYE': 'when the down + right buttons are pressed',
        'BLOCK_RELACHE': 'when the button is released',
        'BLOCK_PHARE_APPUYE': 'when the headlight button is pressed',
        'BLOCK_MOTEUR_GAUCHE': 'left motor: power [PUISSANCE]',
        'BLOCK_MOTEUR_DROIT': 'right motor: power [PUISSANCE]',
        'BLOCK_ARRETER': 'stop motors',
        'BLOCK_ALLUMER_PHARE': 'turn the headlight on',
        'BLOCK_ETEINDRE_PHARE': 'turn the headlight off',
        'BLOCK_INVERSER_PHARE': 'toggle the headlight (on ↔ off)',
    },
}

# (opcode, fonction C++, bouton, texte FR)
HATS = [
    ('BLOCK_HAUT_APPUYE', 'voitureHautHandler', 0, 'quand le bouton haut est appuyé'),
    ('BLOCK_BAS_APPUYE', 'voitureBasHandler', 1, 'quand le bouton bas est appuyé'),
    ('BLOCK_GAUCHE_APPUYE', 'voitureGaucheHandler', 2, 'quand le bouton gauche est appuyé'),
    ('BLOCK_DROITE_APPUYE', 'voitureDroiteHandler', 3, 'quand le bouton droite est appuyé'),
    ('BLOCK_HAUT_GAUCHE_APPUYE', 'voitureHautGaucheHandler', 4, 'quand les boutons haut + gauche sont appuyés'),
    ('BLOCK_HAUT_DROITE_APPUYE', 'voitureHautDroiteHandler', 5, 'quand les boutons haut + droite sont appuyés'),
    ('BLOCK_BAS_GAUCHE_APPUYE', 'voitureBasGaucheHandler', 6, 'quand les boutons bas + gauche sont appuyés'),
    ('BLOCK_BAS_DROITE_APPUYE', 'voitureBasDroiteHandler', 7, 'quand les boutons bas + droite sont appuyés'),
]
HAT_RELACHE = ('BLOCK_RELACHE', 'voitureRelacheHandler', 'voiture.quandRelache(voitureRelacheHandler/*{$INDEX}*/);', 'quand le bouton est relâché')
HAT_PHARE = ('BLOCK_PHARE_APPUYE', 'voiturePhareHandler', 'voiture.quandPhare(voiturePhareHandler/*{$INDEX}*/);', 'quand le bouton phare est appuyé')

# (opcode, code ArduinoC, texte FR, argument nombre ?)
COMMANDS = [
    ('BLOCK_MOTEUR_GAUCHE', "voiture.moteurGauche(/*{{this.PUISSANCE === 'None' ? 0 : this.PUISSANCE}}*/);", 'moteur gauche : puissance [PUISSANCE]', True),
    ('BLOCK_MOTEUR_DROIT', "voiture.moteurDroit(/*{{this.PUISSANCE === 'None' ? 0 : this.PUISSANCE}}*/);", 'moteur droit : puissance [PUISSANCE]', True),
    ('BLOCK_ARRETER', 'voiture.arreter();', 'arrêter les moteurs', False),
    ('BLOCK_ALLUMER_PHARE', 'voiture.allumerPhare();', 'allumer le phare', False),
    ('BLOCK_ETEINDRE_PHARE', 'voiture.eteindrePhare();', 'éteindre le phare', False),
    ('BLOCK_INVERSER_PHARE', 'voiture.inverserPhare();', 'inverser le phare (allumé ↔ éteint)', False),
]

GENERATOR_TEMPLATE = """//( include //)

//( lib //)

//({
    this.$ALL_VARIABLES.length==0?'':this.$ALL_VARIABLES.map(v=>"float "+v+" = 0;").join('\\n')
}//)

//( declare //)

void _delay(float seconds) {
  long endTime = millis() + seconds * 1000;
  while(millis() < endTime) _loop();
}

//(
void setup() {
  //( setup //)
  //( code //)
}
//)

void _loop() {
  //( _loop //)
}

void loop() {
  //( loop //)
  _loop();
}
"""

GENERATOR_CODE = """({
  lang: 'arduinoc',
  template: `<%=template%>`,
  splitor: {
    frame: {
      left: "//(",
      right: "//)",
    },
    expression: {
      left: "/*{",
      right: "}*/",
    }
  },
  reducers: [
    {
      name: 'include',
      reduce: (codes) => {
        let codes1 = []
        for (let code of codes) {
          let codeStr = '';
          if (typeof code === 'string') {
            codeStr = code;
          } else if (typeof code === 'function') {
            codeStr = code();
          }
          if (codes1.indexOf(codeStr) === -1) {
            codes1.push(codeStr);
          }
        }
        if (codes1.length === 0) {
          return undefined;
        }
        return codes1.map(code => {
          return '#include ' + code;
        }).join('\\n') + '\\n'
      }
    }
  ]
})"""

HANDLER_JS = """const ExtHandler = {
    onLoad(app, target) {},
    onUnload(app) {},
    onConnect(app, device) {},
    onDisconnect(app, device) {},
    onStopAll(app, device) {},
    beforeChangeUploadMode(app, device) { return true; },
    afterChangeUploadMode(app, device) { return true; },
    beforeChangeDebugMode(app, device) { return true; },
    afterChangeDebugMode(app, device) { return true; },
    onSelect(app, device) {},
    onUnselect(app, device) {},
    beforeCodeUpload(app, device) {},
    afterCodeUpload(app, device) {},
    onRead(app, device) {},
    beforeFirmwareUpdate(app, device) {},
    afterFirmwareUpdate(app, device) {}
};"""

IMPL_JS = """class ExtImpl {
  constructor() {
    // TODO
  }
}"""


def read_runtime(name):
    with open(os.path.join(ROOT, 'runtime', name), 'r', encoding='utf-8') as fh:
        return fh.read()


def w(path, content, binary=False):
    full = os.path.join(BUILD, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    mode = 'wb' if binary else 'w'
    kw = {} if binary else {'encoding': 'utf-8'}
    with open(full, mode, **kw) as fh:
        fh.write(content)


def js_json(obj):
    return json.dumps(obj, ensure_ascii=False, indent=4) + '\n'


def build():
    if os.path.isdir(BUILD):
        shutil.rmtree(BUILD)
    os.makedirs(BUILD)

    header = read_runtime('Voiture.h')
    cpp = read_runtime('Voiture.cpp')
    sources = [
        {'name': 'src/Voiture.cpp', 'url': 'src/Voiture.cpp', 'fileData': cpp},
        {'name': 'src/Voiture.h', 'url': 'src/Voiture.h', 'fileData': header},
    ]

    include = ['"src/Voiture.h"']
    loop_code = "['voiture.loop();']"
    base_sections = {
        'include': include,
        'lib': '',
        'declare': 'Voiture voiture;',
        'setup': 'voiture.begin();',
        'code': '',
        '_loop': loop_code,
        'loop': '',
    }

    # ------------------------------------------------------------------
    # data.bak/block.json
    # ------------------------------------------------------------------
    blocks_data = []

    def add_block(opcode, block_type, name, gap, args, codes, generator_code, with_branch):
        handler = {
            'onRun': '(args, app, device, block) => {\n  // TODO\n}',
        }
        if with_branch:
            handler['onAdd'] = '(app, device, block) => {\n  // TODO\n}'
            handler['onRemove'] = '(app, device, block) => {\n  // TODO\n}'
        entry = {
            'eid': EID,
            'cid': CID,
            'name': name,
            'opcode': opcode,
            'blockType': block_type,
            'checkboxInFlyout': False,
            'gap': gap,
            'disableOnline': True,
            'disableOffline': False,
            'generatorCode': generator_code,
            'blockState': 'complete',
            'sort': 999,
            'hidden': False,
            'login': False,
            'args': args,
            'handler': handler,
            'codes': {'arduinoc': codes},
            'create_time': NOW,
            'modify_time': NOW,
            'platform': ['mblockpc', 'mblockweb'],
            'uid': UID,
            'id': str(990100 + len(blocks_data)),
        }
        blocks_data.append(entry)

    # Blocs-chapeaux (8 directions + relache + phare)
    for opcode, fn_name, button, label in HATS:
        codes = dict(base_sections)
        codes['code'] = 'voiture.quandBouton(%d, %s/*{$INDEX}*/);' % (button, fn_name)
        codes['declare'] = ("['Voiture voiture;', `void %s/*{$INDEX}*/(){\n  /*{$BRANCH}*/\n}`]" % fn_name)
        add_block(opcode, 'hat', label, 12, [], codes, True, True)

    for opcode, fn_name, code, label in (HAT_RELACHE, HAT_PHARE):
        codes = dict(base_sections)
        codes['code'] = code
        codes['declare'] = ("['Voiture voiture;', `void %s/*{$INDEX}*/(){\n  /*{$BRANCH}*/\n}`]" % fn_name)
        add_block(opcode, 'hat', label, 12, [], codes, True, True)

    # Blocs de commande
    for opcode, code, label, has_number in COMMANDS:
        args = []
        if has_number:
            args = [{'type': 'number', 'name': 'PUISSANCE', 'val': 150}]
        codes = dict(base_sections)
        codes['code'] = code
        builder_name = label.replace('[PUISSANCE]', '@[PUISSANCE](number)')
        add_block(opcode, 'command', builder_name, 36 if has_number else 12, args, codes, False, False)

    w('data.bak/block.json', js_json(blocks_data))

    # ------------------------------------------------------------------
    # data.bak/categroy.json + facepanel.json
    # ------------------------------------------------------------------
    category = [{
        'eid': EID,
        'identify': 'cate_voiture',
        'name': 'Voiture',
        'menuIconURI': '',
        'blockIcon': {'name': 'category.svg', 'url': 'imgs/category.svg'},
        'colors': '#3F7FD6',
        'sort': 999,
        'create_time': NOW,
        'modify_time': NOW,
        'uid': UID,
        'id': CID,
    }]
    w('data.bak/categroy.json', js_json(category))
    w('data.bak/facepanel.json', '[]\n')

    # ------------------------------------------------------------------
    # data.bak/translate.json (fr + en)
    # ------------------------------------------------------------------
    trans = []
    for lang in ('fr', 'en'):
        for key, value in TRANSLATIONS[lang].items():
            trans.append({
                'key': key,
                'value': value,
                'eid': EID,
                'lang': lang,
                'sort': 999,
                'create_time': NOW,
                'modify_time': NOW,
                'uid': UID,
                'id': str(991000 + len(trans)),
            })
    w('data.bak/translate.json', js_json(trans))

    # ------------------------------------------------------------------
    # data.bak/ext.json
    # ------------------------------------------------------------------
    ext = {
        'device': False,
        'identify': ID,
        'version': VERSION,
        'name': 'Voiture',
        'description': DESC_FR,
        'cover': {'name': 'icon.png', 'url': 'res/icon.png'},
        'targets': ['arduino_uno'],
        'extApiVersion': ['1.0.1', '1.0.3', '1.0.4', '1.0.5', '1.0.6'],
        'sort': 999,
        'codeTypes': ['arduinoc'],
        'generator': {
            'arduinoc': {
                'template': GENERATOR_TEMPLATE,
                'generator': GENERATOR_CODE,
                'snippets': '{}',
                'sources': sources,
            }
        },
        'main': '',
        'sourceFiles': '',
        'code': '',
        'handler': HANDLER_JS,
        'impl': IMPL_JS,
        'options': {
            'arduino_uno': {
                'middlewares': [{'name': 'arduino', 'isCustom': False}]
            }
        },
        'originVersion': VERSION,
        'platform': ['mblockpc', 'mblockweb'],
        'homepage': '',
        'fromScratch3': False,
        'id': EID,
    }
    w('data.bak/ext.json', js_json(ext))

    # ------------------------------------------------------------------
    # src/ : langues
    # ------------------------------------------------------------------
    for lang in LANGS:
        values = TRANSLATIONS.get(lang, TRANSLATIONS['fr'])
        w('src/langs/%s.js' % lang, 'export default ' + json.dumps(values, ensure_ascii=False, indent=4) + ';\n')
    lang_imports = []
    lang_keys = []
    for lang in LANGS:
        var = lang.replace('-', '_')
        lang_imports.append("import %s from './%s.js';" % (var, lang))
        lang_keys.append("    '%s': %s" % (lang, var))
    w('src/langs/index.js', '\n'.join(lang_imports) + '\n\nconst langs = {\n' + ',\n'.join(lang_keys) + '\n};\n\nexport default langs;\n')

    # ------------------------------------------------------------------
    # src/cates/...
    # ------------------------------------------------------------------
    funcs_hat = [b['opcode'] for b in blocks_data if b['blockType'] == 'hat']
    all_opcodes = [b['opcode'] for b in blocks_data]

    blocks_js_lines = ["const blocks = (extFacePanels) => (["]
    items = []
    for b in blocks_data:
        op = b['opcode']
        args_js = {}
        if b['args']:
            for a in b['args']:
                args_js[a['name']] = {'type': a['type'], 'defaultValue': a['val']}
        if b['blockType'] == 'hat':
            sections_js = (
                '{\n'
                '                        "include": ["\\"src/Voiture.h\\""],\n'
                '                        "declare": this.funcs.%sCodesDeclare,\n'
                '                        "setup": `voiture.begin();`,\n'
                '                        "_loop": this.funcs.%sCodesLoop\n'
                '                    }' % (op.lower(), op.lower())
            )
        else:
            sections_js = (
                '{\n'
                '                        "include": ["\\"src/Voiture.h\\""],\n'
                '                        "declare": `Voiture voiture;`,\n'
                '                        "setup": `voiture.begin();`,\n'
                '                        "_loop": this.funcs.%sCodesLoop\n'
                '                    }' % op.lower()
            )
        handler_js = 'this.funcs.%s' % op
        gap = b['gap']
        args_text = json.dumps(args_js, ensure_ascii=False)
        code_js = json.dumps(b['codes']['arduinoc']['code'], ensure_ascii=False)
        items.append(
            '    {\n'
            '        "opcode": "%s",\n'
            '        "blockType": "%s",\n'
            '        "checkboxInFlyout": false,\n'
            '        "hidden": false,\n'
            '        "gap": %d,\n'
            '        "arguments": %s,\n'
            '        "branchCount": 0,\n'
            '        "platform": ["mblockpc", "mblockweb"],\n'
            '        "codes": {\n'
            '            "arduinoc": {\n'
            '                "code": %s,\n'
            '                "sections": %s\n'
            '            }\n'
            '        },\n'
            '        "handler": %s\n'
            '    }' % (op, b['blockType'], gap, args_text, code_js, sections_js, handler_js)
        )
    blocks_js_lines.append(',\n'.join(items))
    blocks_js_lines.append(']);\n\nexport default blocks;\n')
    w('src/cates/cate_voiture/blocks.js', '\n'.join(blocks_js_lines))
    w('src/cates/cate_voiture/index.js', """import blocks from './blocks.js';

const cate_voiture = (facepanels) => ({
    "name": "cate_voiture",
    "colors": [
        "#3F7FD6",
        "#2F6BC0",
        "#2559A8"
    ],
    "menuIconURI": "",
    "blockIcon": {
        "type": "image",
        "width": 28,
        "height": 26,
        "src": window.MbApi.getExtResPath('voiture_stage/imgs/category.svg', 'voiture_stage')
    },
    "blocks": blocks(facepanels),
    "menus": {}
});

export default cate_voiture;
""")
    w('src/cates/index.js', """import cate_voiture from './cate_voiture/index.js';

const cates = (facepanels) => ([
    cate_voiture(facepanels)
]);

export default cates;
""")

    # ------------------------------------------------------------------
    # src/generators.js, snippets.js, arduinosources.js, facepanels.js, exthandler.js
    # ------------------------------------------------------------------
    gen_js = GENERATOR_CODE.replace('<%=template%>', GENERATOR_TEMPLATE.replace('`', '\\`').replace('${', '\\${'))
    w('src/generators.js', 'export default [' + gen_js + '];\n')
    w('src/snippets.js', 'export default [\n    "arduinoc: {}"\n];\n')
    w('src/arduinosources.js', 'export default ' + json.dumps(sources, ensure_ascii=False, indent=4) + ';\n')
    w('src/facepanels.js', 'export default {};\n')
    w('src/exthandler.js', HANDLER_JS + '\n\nexport default ExtHandler;\n')

    # ------------------------------------------------------------------
    # src/index.js (source lisible ; l'index.js compile a la racine est le bundle UMD)
    # ------------------------------------------------------------------
    start_blocks = [op for op in all_opcodes if any(b['opcode'] == op and b['blockType'] == 'hat' for b in blocks_data)]
    w('src/index.js', """import cates from './cates';
import extTranslationMap from './langs';
import codeSnippets from './snippets';
import extGenerators from './generators';
import arduinoSources from './arduinosources';
import facepanels from './facepanels';
import extHandler from './exthandler';

const extSources = {
    arduino: arduinoSources
};

class ExtVoiture {
    getInfo() {
        return {
            id: '%s',
            targets: [{
                name: 'arduino_uno',
                options: {
                    upload: {
                        middlewares: [{
                            name: 'arduino',
                            params: {
                                sources: extSources.arduino
                            }
                        }]
                    }
                }
            }],
            codeTypes: ['arduinoc'],
            version: '%s',
            platform: ['mblockpc', 'mblockweb'],
            categories: cates(facepanels),
            generators: extGenerators,
            translationMap: extTranslationMap,
            snippets: codeSnippets,
            generatorStartBlocks: %s,
            feature: [],
            mustLoginBlocks: [],
            disabledOffline: [],
            disabledOnline: []
        };
    }

    getHandler() {
        return extHandler;
    }
}

export default ExtVoiture;
""" % (ID, VERSION, json.dumps(start_blocks)))

    # ------------------------------------------------------------------
    # manifest.json, index.js (bundle UMD existant), imgs/, res/, i18n/
    # ------------------------------------------------------------------
    manifest = {
        'id': ID,
        'iconURL': ID + '/imgs/icon.png',
        'coverURL': './res/icon.png',
        'name': NAME,
        'description': DESC,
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
        'feature': [],
    }
    w('manifest.json', js_json(manifest))

    # index.js compile (bundle UMD v2.1.2 deja present dans le .mext client)
    mext_client = os.path.join(os.path.dirname(ROOT), 'voiture_stage.mext')
    if os.path.exists(mext_client):
        with zipfile.ZipFile(mext_client) as zf:
            w('index.js', zf.read('index.js'), binary=True)
    else:
        raise SystemExit('index.js compile introuvable : %s' % mext_client)

    for src, dst in ((os.path.join(ROOT, 'icons', 'icon.png'), 'imgs/icon.png'),
                     (os.path.join(ROOT, 'icons', 'icon.png'), 'res/icon.png'),
                     (os.path.join(ROOT, 'icons', 'category.svg'), 'imgs/category.svg')):
        os.makedirs(os.path.dirname(os.path.join(BUILD, dst)), exist_ok=True)
        shutil.copyfile(src, os.path.join(BUILD, dst))

    for lang in LANGS:
        values = TRANSLATIONS.get(lang, TRANSLATIONS['fr'])
        w('i18n/%s.json' % lang, js_json(values))

    # ------------------------------------------------------------------
    # Archive .mext
    # ------------------------------------------------------------------
    tmp = OUT + '.tmp'
    with zipfile.ZipFile(tmp, 'w', zipfile.ZIP_DEFLATED) as zf:
        # entrees de dossiers explicites (JSZip / Extension Builder les attend,
        # notamment "data.bak/" pour detecter le paquet importable)
        for base, dirs, _names in os.walk(BUILD):
            for d in sorted(dirs):
                full = os.path.join(base, d)
                arc = os.path.relpath(full, BUILD).replace(os.sep, '/') + '/'
                zf.writestr(arc, b'')
        for base, _dirs, names in os.walk(BUILD):
            for n in sorted(names):
                full = os.path.join(base, n)
                arc = os.path.relpath(full, BUILD).replace(os.sep, '/')
                zf.write(full, arc)
    os.replace(tmp, OUT)
    print('OK :', OUT)
    with zipfile.ZipFile(OUT) as zf:
        print('Fichiers :', len(zf.namelist()))
        for n in zf.namelist():
            print(' ', n)


if __name__ == '__main__':
    build()
