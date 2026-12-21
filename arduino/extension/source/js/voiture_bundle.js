/* Extension mBlock 5 « Voiture » — bundle UMD (genere par build.py).
 * Construit sur le modele de l'extension officielle « Upload Mode Broadcast »
 * (meme structure de bundle, meme mecanisme de blocs-chapeaux $INDEX / $BRANCH).
 */
(function (global, factory) {
  if (typeof define === 'function' && define.amd) {
    define(['exports'], factory);
  } else if (typeof exports !== 'undefined') {
    factory(exports);
  } else {
    var mod = { exports: {} };
    factory(mod.exports);
    global.unknown = mod.exports;
  }
})(this, function (exports) {
  Object.defineProperty(exports, '__esModule', { value: true });
  exports.default = void 0;

  var EXT_ID = 'voiture_stage';
  var EXT_VERSION = '2.1.2';

  // Sources C++ envoyees au middleware Arduino lors du televersement.
  // Placeholder remplace par build.py.
  var arduinoSources = __SOURCES_JSON__;

  var extSources = {
    arduino: arduinoSources
  };

  // Handler de cycle de vie de l'extension (mode en direct non utilise :
  // les blocs sont prevus pour le mode Televerser).
  var extHandler = {
    onLoad: function (app, target) {},
    onUnload: function (app) {},
    onConnect: function (app, device) {},
    onDisconnect: function (app, device) {},
    onStopAll: function (app, device) {},
    beforeChangeUploadMode: function (app, device) { return true; },
    afterChangeUploadMode: function (app, device) { return true; },
    beforeChangeDebugMode: function (app, device) { return true; },
    afterChangeDebugMode: function (app, device) { return true; },
    onSelect: function (app, device) {},
    onUnselect: function (app, device) {},
    beforeCodeUpload: function (app, device) {},
    afterCodeUpload: function (app, device) {},
    onRead: function (app, device) {},
    beforeFirmwareUpdate: function (app, device) {},
    afterFirmwareUpdate: function (app, device) {}
  };

  // Modele de generation de code Arduino C (identique a celui de l'extension
  // officielle « Upload Mode Broadcast », qui fonctionne en mode Televerser
  // sur Arduino Uno avec des blocs-chapeaux personnalises).
  var extGenerators = [{
    lang: 'arduinoc',
    template: `//( include //)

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
`,
    splitor: {
      frame: {
        left: '//(',
        right: '//)'
      },
      expression: {
        left: '/*{',
        right: '}*/'
      }
    },
    reducers: [{
      name: 'include',
      reduce: function (codes) {
        var codes1 = [];
        for (var i = 0; i < codes.length; i++) {
          var code = codes[i];
          var codeStr = '';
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
        return codes1.map(function (c) {
          return '#include ' + c;
        }).join('\n') + '\n';
      }
    }]
  }];

  var translationMap = {
    fr: {
      voiture_stage: 'Voiture',
      extensionName: 'Voiture',
      extensionDescription: 'Blocs pour piloter la voiture : 8 directions du joystick, moteurs gauche / droit, phare et vitesse estimée renvoyée à l’application.',
      cate_voiture: 'Voiture',
      BLOCK_HAUT_APPUYE: 'quand le bouton haut est appuyé',
      BLOCK_BAS_APPUYE: 'quand le bouton bas est appuyé',
      BLOCK_GAUCHE_APPUYE: 'quand le bouton gauche est appuyé',
      BLOCK_DROITE_APPUYE: 'quand le bouton droite est appuyé',
      BLOCK_HAUT_GAUCHE_APPUYE: 'quand les boutons haut + gauche sont appuyés',
      BLOCK_HAUT_DROITE_APPUYE: 'quand les boutons haut + droite sont appuyés',
      BLOCK_BAS_GAUCHE_APPUYE: 'quand les boutons bas + gauche sont appuyés',
      BLOCK_BAS_DROITE_APPUYE: 'quand les boutons bas + droite sont appuyés',
      BLOCK_RELACHE: 'quand le bouton est relâché',
      BLOCK_PHARE_APPUYE: 'quand le bouton phare est appuyé',
      BLOCK_MOTEUR_GAUCHE: 'moteur gauche : puissance [PUISSANCE]',
      BLOCK_MOTEUR_DROIT: 'moteur droit : puissance [PUISSANCE]',
      BLOCK_ARRETER: 'arrêter les moteurs',
      BLOCK_ALLUMER_PHARE: 'allumer le phare',
      BLOCK_ETEINDRE_PHARE: 'éteindre le phare',
      BLOCK_INVERSER_PHARE: 'inverser le phare (allumé ↔ éteint)'
    },
    en: {
      voiture_stage: 'Voiture',
      extensionName: 'Voiture',
      extensionDescription: 'Blocks to drive the car: 8 joystick directions, left / right motors, headlight and estimated speed sent back to the app.',
      cate_voiture: 'Voiture',
      BLOCK_HAUT_APPUYE: 'when the up button is pressed',
      BLOCK_BAS_APPUYE: 'when the down button is pressed',
      BLOCK_GAUCHE_APPUYE: 'when the left button is pressed',
      BLOCK_DROITE_APPUYE: 'when the right button is pressed',
      BLOCK_HAUT_GAUCHE_APPUYE: 'when the up + left buttons are pressed',
      BLOCK_HAUT_DROITE_APPUYE: 'when the up + right buttons are pressed',
      BLOCK_BAS_GAUCHE_APPUYE: 'when the down + left buttons are pressed',
      BLOCK_BAS_DROITE_APPUYE: 'when the down + right buttons are pressed',
      BLOCK_RELACHE: 'when the button is released',
      BLOCK_PHARE_APPUYE: 'when the headlight button is pressed',
      BLOCK_MOTEUR_GAUCHE: 'left motor: power [PUISSANCE]',
      BLOCK_MOTEUR_DROIT: 'right motor: power [PUISSANCE]',
      BLOCK_ARRETER: 'stop motors',
      BLOCK_ALLUMER_PHARE: 'turn the headlight on',
      BLOCK_ETEINDRE_PHARE: 'turn the headlight off',
      BLOCK_INVERSER_PHARE: 'toggle the headlight (on ↔ off)'
    }
  };

  // ------------------------------------------------------------------
  // Fabriques de blocs
  // ------------------------------------------------------------------
  var PLATFORMS = ['mblockpc', 'mblockweb'];
  var INCLUDE = ['"src/Voiture.h"'];

  function sections(declare) {
    return {
      include: INCLUDE,
      declare: declare,
      setup: 'voiture.begin();',
      _loop: ['voiture.loop();']
    };
  }

  function hatBlock(opcode, fnName, code, handler) {
    return {
      opcode: opcode,
      blockType: 'hat',
      checkboxInFlyout: false,
      hidden: false,
      gap: 12,
      arguments: {},
      branchCount: 0,
      platform: PLATFORMS,
      codes: {
        arduinoc: {
          code: code,
          sections: sections([
            'Voiture voiture;',
            'void ' + fnName + '/*{$INDEX}*/(){\n  /*{$BRANCH}*/\n}'
          ])
        }
      },
      handler: handler
    };
  }

  function motorBlock(opcode, method, handler) {
    return {
      opcode: opcode,
      blockType: 'command',
      checkboxInFlyout: false,
      hidden: false,
      gap: 36,
      arguments: {
        PUISSANCE: {
          type: 'number',
          defaultValue: 150
        }
      },
      branchCount: 0,
      platform: PLATFORMS,
      codes: {
        arduinoc: {
          code: 'voiture.' + method + '(/*{{this.PUISSANCE === \'None\' ? 0 : this.PUISSANCE}}*/);',
          sections: sections('Voiture voiture;')
        }
      },
      handler: handler
    };
  }

  function stopBlock(handler) {
    return {
      opcode: 'BLOCK_ARRETER',
      blockType: 'command',
      checkboxInFlyout: false,
      hidden: false,
      gap: 12,
      arguments: {},
      branchCount: 0,
      platform: PLATFORMS,
      codes: {
        arduinoc: {
          code: 'voiture.arreter();',
          sections: sections('Voiture voiture;')
        }
      },
      handler: handler
    };
  }

  function actionBlock(opcode, code, handler) {
    return {
      opcode: opcode,
      blockType: 'command',
      checkboxInFlyout: false,
      hidden: false,
      gap: 12,
      arguments: {},
      branchCount: 0,
      platform: PLATFORMS,
      codes: {
        arduinoc: {
          code: code,
          sections: sections('Voiture voiture;')
        }
      },
      handler: handler
    };
  }

  // ------------------------------------------------------------------
  // Classe d'extension
  // ------------------------------------------------------------------
  function ExtVoiture() {
    this.funcs = {
      BLOCK_HAUT_APPUYE: { onRun: function () {}, onAdd: function () {}, onRemove: function () {} },
      BLOCK_BAS_APPUYE: { onRun: function () {}, onAdd: function () {}, onRemove: function () {} },
      BLOCK_GAUCHE_APPUYE: { onRun: function () {}, onAdd: function () {}, onRemove: function () {} },
      BLOCK_DROITE_APPUYE: { onRun: function () {}, onAdd: function () {}, onRemove: function () {} },
      BLOCK_HAUT_GAUCHE_APPUYE: { onRun: function () {}, onAdd: function () {}, onRemove: function () {} },
      BLOCK_HAUT_DROITE_APPUYE: { onRun: function () {}, onAdd: function () {}, onRemove: function () {} },
      BLOCK_BAS_GAUCHE_APPUYE: { onRun: function () {}, onAdd: function () {}, onRemove: function () {} },
      BLOCK_BAS_DROITE_APPUYE: { onRun: function () {}, onAdd: function () {}, onRemove: function () {} },
      BLOCK_RELACHE: { onRun: function () {}, onAdd: function () {}, onRemove: function () {} },
      BLOCK_PHARE_APPUYE: { onRun: function () {}, onAdd: function () {}, onRemove: function () {} },
      BLOCK_MOTEUR_GAUCHE: { onRun: function () {} },
      BLOCK_MOTEUR_DROIT: { onRun: function () {} },
      BLOCK_ARRETER: { onRun: function () {} },
      BLOCK_ALLUMER_PHARE: { onRun: function () {} },
      BLOCK_ETEINDRE_PHARE: { onRun: function () {} },
      BLOCK_INVERSER_PHARE: { onRun: function () {} }
    };
  }

  ExtVoiture.prototype.getInfo = function () {
    var f = this.funcs;
    return {
      id: EXT_ID,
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
      version: EXT_VERSION,
      platform: PLATFORMS,
      categories: [{
        name: 'cate_voiture',
        colors: ['#3F7FD6', '#2F6BC0', '#2559A8'],
        menuIconURI: '',
        blockIcon: null,
        menus: {},
        blocks: [
          hatBlock('BLOCK_HAUT_APPUYE', 'voitureHautHandler',
            'voiture.quandBouton(0, voitureHautHandler/*{$INDEX}*/);', f.BLOCK_HAUT_APPUYE),
          hatBlock('BLOCK_BAS_APPUYE', 'voitureBasHandler',
            'voiture.quandBouton(1, voitureBasHandler/*{$INDEX}*/);', f.BLOCK_BAS_APPUYE),
          hatBlock('BLOCK_GAUCHE_APPUYE', 'voitureGaucheHandler',
            'voiture.quandBouton(2, voitureGaucheHandler/*{$INDEX}*/);', f.BLOCK_GAUCHE_APPUYE),
          hatBlock('BLOCK_DROITE_APPUYE', 'voitureDroiteHandler',
            'voiture.quandBouton(3, voitureDroiteHandler/*{$INDEX}*/);', f.BLOCK_DROITE_APPUYE),
          hatBlock('BLOCK_HAUT_GAUCHE_APPUYE', 'voitureHautGaucheHandler',
            'voiture.quandBouton(4, voitureHautGaucheHandler/*{$INDEX}*/);', f.BLOCK_HAUT_GAUCHE_APPUYE),
          hatBlock('BLOCK_HAUT_DROITE_APPUYE', 'voitureHautDroiteHandler',
            'voiture.quandBouton(5, voitureHautDroiteHandler/*{$INDEX}*/);', f.BLOCK_HAUT_DROITE_APPUYE),
          hatBlock('BLOCK_BAS_GAUCHE_APPUYE', 'voitureBasGaucheHandler',
            'voiture.quandBouton(6, voitureBasGaucheHandler/*{$INDEX}*/);', f.BLOCK_BAS_GAUCHE_APPUYE),
          hatBlock('BLOCK_BAS_DROITE_APPUYE', 'voitureBasDroiteHandler',
            'voiture.quandBouton(7, voitureBasDroiteHandler/*{$INDEX}*/);', f.BLOCK_BAS_DROITE_APPUYE),
          hatBlock('BLOCK_RELACHE', 'voitureRelacheHandler',
            'voiture.quandRelache(voitureRelacheHandler/*{$INDEX}*/);', f.BLOCK_RELACHE),
          hatBlock('BLOCK_PHARE_APPUYE', 'voiturePhareHandler',
            'voiture.quandPhare(voiturePhareHandler/*{$INDEX}*/);', f.BLOCK_PHARE_APPUYE),
          motorBlock('BLOCK_MOTEUR_GAUCHE', 'moteurGauche', f.BLOCK_MOTEUR_GAUCHE),
          motorBlock('BLOCK_MOTEUR_DROIT', 'moteurDroit', f.BLOCK_MOTEUR_DROIT),
          stopBlock(f.BLOCK_ARRETER),
          actionBlock('BLOCK_ALLUMER_PHARE', 'voiture.allumerPhare();', f.BLOCK_ALLUMER_PHARE),
          actionBlock('BLOCK_ETEINDRE_PHARE', 'voiture.eteindrePhare();', f.BLOCK_ETEINDRE_PHARE),
          actionBlock('BLOCK_INVERSER_PHARE', 'voiture.inverserPhare();', f.BLOCK_INVERSER_PHARE)
        ]
      }],
      generators: extGenerators,
      translationMap: translationMap,
      snippets: { arduinoc: {} },
      generatorStartBlocks: [
        'BLOCK_HAUT_APPUYE',
        'BLOCK_BAS_APPUYE',
        'BLOCK_GAUCHE_APPUYE',
        'BLOCK_DROITE_APPUYE',
        'BLOCK_HAUT_GAUCHE_APPUYE',
        'BLOCK_HAUT_DROITE_APPUYE',
        'BLOCK_BAS_GAUCHE_APPUYE',
        'BLOCK_BAS_DROITE_APPUYE',
        'BLOCK_RELACHE',
        'BLOCK_PHARE_APPUYE'
      ],
      feature: [],
      mustLoginBlocks: [],
      disabledOffline: [],
      disabledOnline: []
    };
  };

  ExtVoiture.prototype.getHandler = function () {
    return extHandler;
  };

  exports.default = ExtVoiture;
});
