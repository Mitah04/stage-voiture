#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Verifie le bundle JS genere (build/voiture_stage/index.js) dans QuickJS.

Necessite le module Python « quickjs » (pip install quickjs) et le bundle deja
construit (python3 build.py). Sort en erreur si une verification echoue.
"""
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

try:
    import quickjs
except ImportError:
    print('SKIP : module python « quickjs » absent (pip install quickjs pour executer ce test)')
    sys.exit(0)

bundle_path = os.path.join(ROOT, 'build', 'voiture_stage', 'index.js')
with open(bundle_path, encoding='utf-8') as fh:
    bundle = fh.read()

EXPECTED_BLOCKS = [
    ['BLOCK_HAUT_APPUYE', 'hat', 0],
    ['BLOCK_BAS_APPUYE', 'hat', 1],
    ['BLOCK_GAUCHE_APPUYE', 'hat', 2],
    ['BLOCK_DROITE_APPUYE', 'hat', 3],
    ['BLOCK_HAUT_GAUCHE_APPUYE', 'hat', 4],
    ['BLOCK_HAUT_DROITE_APPUYE', 'hat', 5],
    ['BLOCK_BAS_GAUCHE_APPUYE', 'hat', 6],
    ['BLOCK_BAS_DROITE_APPUYE', 'hat', 7],
    ['BLOCK_RELACHE', 'hat', None],
    ['BLOCK_PHARE_APPUYE', 'hat', None],
    ['BLOCK_MOTEUR_GAUCHE', 'command', None],
    ['BLOCK_MOTEUR_DROIT', 'command', None],
    ['BLOCK_ARRETER', 'command', None],
    ['BLOCK_ALLUMER_PHARE', 'command', None],
    ['BLOCK_ETEINDRE_PHARE', 'command', None],
    ['BLOCK_INVERSER_PHARE', 'command', None],
]

harness = r'''
var exports = {};
var window = {};
var result = {};

function check(cond, msg) { if (!cond) { throw new Error('ECHEC: ' + msg); } }

CODE_PLACEHOLDER
var EXPECTED = EXPECTED_PLACEHOLDER;
var Ext = exports.default;
check(typeof Ext === 'function', 'exports.default est une classe/fonction');
var ext = new Ext();
var info = ext.getInfo();
check(info.id === 'voiture_stage', 'id de l extension');
check(info.version === '2.1.0', 'version 2.1.0');
check(info.codeTypes.length === 1 && info.codeTypes[0] === 'arduinoc', 'codeTypes = arduinoc');
check(info.platform.indexOf('mblockpc') >= 0 && info.platform.indexOf('mblockweb') >= 0, 'platforms');
check(Array.isArray(info.targets) && info.targets.length === 1, 'un seul target');
check(info.targets[0].name === 'arduino_uno', 'target arduino_uno');
var mw = info.targets[0].options.upload.middlewares[0];
check(mw.name === 'arduino', 'middleware arduino');
check(mw.params.sources.length === 2, '2 sources C++');
check(mw.params.sources[0].filename === 'src/Voiture.h', 'source header');
check(mw.params.sources[1].filename === 'src/Voiture.cpp', 'source cpp');
check(mw.params.sources[1].code.indexOf('SoftwareSerial bt') >= 0, 'cpp embarque');
check(mw.params.sources[0].code.indexOf('STATE:<mode>,<vitesse_estimee_cm_s>,<led>') >= 0, 'entete protocole v2');
check(mw.params.sources[1].code.indexOf('_rxBuf') >= 0, 'parser de lignes embarque');
check(mw.params.sources[0].code.indexOf('VOITURE_PIN_PHARE 13') >= 0, 'broche phare D13 dans l entete');
check(mw.params.sources[1].code.indexOf('quandPhare') >= 0 && mw.params.sources[1].code.indexOf('inverserPhare') >= 0, 'blocs phare embarques');

check(Array.isArray(info.categories) && info.categories.length === 1, 'une categorie');
var cat = info.categories[0];
check(cat.name === 'cate_voiture', 'nom de categorie');
var blocks = cat.blocks;
check(blocks.length === EXPECTED.length, 'nombre de blocs (16)');
var fr = info.translationMap.fr;
var en = info.translationMap.en;
var HANDLERS = ['voitureHautHandler','voitureBasHandler','voitureGaucheHandler','voitureDroiteHandler','voitureHautGaucheHandler','voitureHautDroiteHandler','voitureBasGaucheHandler','voitureBasDroiteHandler'];
EXPECTED.forEach(function (e, i) {
  var b = blocks[i], op = e[0];
  check(b.opcode === op, 'opcode ' + op);
  check(b.blockType === e[1], 'type ' + op);
  check(!!b.handler, 'handler ' + op);
  check(!!b.codes && !!b.codes.arduinoc, 'codes arduinoc ' + op);
  check(typeof b.codes.arduinoc.code === 'string' && b.codes.arduinoc.code.length > 0, 'code ' + op);
  check(!!b.codes.arduinoc.sections, 'sections ' + op);
  check(typeof fr[op] === 'string' && fr[op].length > 0, 'traduction fr ' + op);
  check(typeof en[op] === 'string' && en[op].length > 0, 'traduction en ' + op);
  if (e[2] !== null) {
    check(b.codes.arduinoc.code === 'voiture.quandBouton(' + e[2] + ', ' + HANDLERS[e[2]] + '/*{$INDEX}*/);', 'code bouton ' + op);
    check(b.codes.arduinoc.sections.declare[1].indexOf('void ' + HANDLERS[e[2]] + '/*{$INDEX}*/()') === 0, 'handler unique ' + op);
  }
});
check(blocks[8].codes.arduinoc.code === 'voiture.quandRelache(voitureRelacheHandler/*{$INDEX}*/);', 'code relache');
check(blocks[9].codes.arduinoc.code === 'voiture.quandPhare(voiturePhareHandler/*{$INDEX}*/);', 'code phare appuye');
check(fr.cate_voiture === 'Voiture', 'traduction categorie');
check(fr.BLOCK_HAUT_APPUYE === 'quand le bouton haut est appuyé', 'libelle bloc haut');
check(fr.BLOCK_HAUT_GAUCHE_APPUYE === 'quand les boutons haut + gauche sont appuyés', 'libelle bloc haut+gauche');
check(fr.BLOCK_BAS_DROITE_APPUYE === 'quand les boutons bas + droite sont appuyés', 'libelle bloc bas+droite');
check(fr.BLOCK_PHARE_APPUYE === 'quand le bouton phare est appuyé', 'libelle bloc phare');
check(fr.BLOCK_MOTEUR_GAUCHE === 'moteur gauche : puissance [PUISSANCE]', 'libelle bloc moteur gauche');
check(fr.BLOCK_ALLUMER_PHARE === 'allumer le phare', 'libelle allumer phare');
check(fr.BLOCK_ETEINDRE_PHARE === 'éteindre le phare', 'libelle eteindre phare');
check(fr.BLOCK_INVERSER_PHARE === 'inverser le phare (allumé ↔ éteint)', 'libelle inverser phare');

// Verification detaillee des 10 blocs-chapeaux
EXPECTED.slice(0, 10).forEach(function (e, i) {
  var b = blocks[i], op = e[0];
  var sections = b.codes.arduinoc.sections;
  check(Array.isArray(sections.declare) && sections.declare.length === 2, 'declare hat ' + op);
  check(sections.declare[0] === 'Voiture voiture;', 'declare Voiture ' + op);
  check(sections.declare[1].indexOf('/*{$INDEX}*/') >= 0, 'declare $INDEX ' + op);
  check(sections.declare[1].indexOf('/*{$BRANCH}*/') >= 0, 'declare $BRANCH ' + op);
  check(sections.setup === 'voiture.begin();', 'setup hat ' + op);
  check(Array.isArray(sections._loop) && sections._loop[0] === 'voiture.loop();', '_loop hat ' + op);
  check(Array.isArray(sections.include) && sections.include[0] === '"src/Voiture.h"', 'include hat ' + op);
  check(b.codes.arduinoc.code.indexOf('/*{$INDEX}*/') >= 0, 'code $INDEX ' + op);
});
check(blocks[4].codes.arduinoc.sections.declare[1].indexOf('void voitureHautGaucheHandler/*{$INDEX}*/()') === 0, 'handler bouton');
check(blocks[8].codes.arduinoc.sections.declare[1].indexOf('void voitureRelacheHandler/*{$INDEX}*/()') === 0, 'handler relache');
check(blocks[9].codes.arduinoc.sections.declare[1].indexOf('void voiturePhareHandler/*{$INDEX}*/()') === 0, 'handler phare');

// Blocs moteurs
[10, 11].forEach(function (i) {
  var b = blocks[i];
  check(b.arguments && b.arguments.PUISSANCE && b.arguments.PUISSANCE.type === 'number', 'arg PUISSANCE ' + b.opcode);
  check(b.arguments.PUISSANCE.defaultValue === 150, 'defaut 150 ' + b.opcode);
  check(b.codes.arduinoc.code.indexOf('/*{{this.PUISSANCE === \'None\' ? 0 : this.PUISSANCE}}*/') >= 0, 'expression PUISSANCE ' + b.opcode);
  check(b.codes.arduinoc.sections.declare === 'Voiture voiture;', 'declare moteur ' + b.opcode);
  check(b.codes.arduinoc.sections.setup === 'voiture.begin();', 'setup moteur ' + b.opcode);
  check(b.codes.arduinoc.sections._loop[0] === 'voiture.loop();', '_loop moteur ' + b.opcode);
});
check(blocks[10].codes.arduinoc.code === "voiture.moteurGauche(/*{{this.PUISSANCE === 'None' ? 0 : this.PUISSANCE}}*/);", 'code moteur gauche');
check(blocks[11].codes.arduinoc.code === "voiture.moteurDroit(/*{{this.PUISSANCE === 'None' ? 0 : this.PUISSANCE}}*/);", 'code moteur droit');
check(blocks[12].codes.arduinoc.code === 'voiture.arreter();', 'code arreter');
check(blocks[12].arguments && Object.keys(blocks[12].arguments).length === 0, 'arreter sans argument');

// Blocs phare
check(blocks[13].codes.arduinoc.code === 'voiture.allumerPhare();', 'code allumer phare');
check(blocks[14].codes.arduinoc.code === 'voiture.eteindrePhare();', 'code eteindre phare');
check(blocks[15].codes.arduinoc.code === 'voiture.inverserPhare();', 'code inverser phare');
[13, 14, 15].forEach(function (i) {
  var sec = blocks[i].codes.arduinoc.sections;
  check(blocks[i].arguments && Object.keys(blocks[i].arguments).length === 0, 'sans argument ' + blocks[i].opcode);
  check(sec.declare === 'Voiture voiture;' && sec.setup === 'voiture.begin();' && sec._loop[0] === 'voiture.loop();', 'sections phare ' + blocks[i].opcode);
  check(Array.isArray(sec.include) && sec.include[0] === '"src/Voiture.h"', 'include phare ' + blocks[i].opcode);
});

// Start blocks et generateur
check(Array.isArray(info.generatorStartBlocks) && info.generatorStartBlocks.length === 10, '10 generatorStartBlocks');
EXPECTED.slice(0, 10).forEach(function (e) {
  check(info.generatorStartBlocks.indexOf(e[0]) >= 0, 'start block ' + e[0]);
});
check(Array.isArray(info.generators) && info.generators.length === 1 && info.generators[0].lang === 'arduinoc', 'generateur arduinoc');
check(info.generators[0].template.indexOf('//( declare //)') >= 0, 'template declare');
check(info.generators[0].template.indexOf('//( _loop //)') >= 0, 'template _loop');
check(typeof ext.getHandler() === 'object', 'handler de cycle de vie');

result = { ok: true, blocks: blocks.map(function (b) { return b.opcode; }) };
'''
harness = harness.replace('EXPECTED_PLACEHOLDER', json.dumps(EXPECTED_BLOCKS))
harness = harness.replace('CODE_PLACEHOLDER', bundle)
ctx = quickjs.Context()
ctx.eval('var __out = (function(){\n' + harness + '\nreturn JSON.stringify(result);\n})();')
out = ctx.get('__out')
res = json.loads(out)
print('Bundle JS : OK —', len(res['blocks']), 'blocs :', ', '.join(res['blocks']))
