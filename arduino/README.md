# Partie voiture (Arduino Uno R3 + L298N + HC-06)

Ce dossier regroupe le code et les fichiers de la voiture, à utiliser avec l'application
Android de ce dépôt (`Toy Car Controller` v0.2.0).

## Contenu

| Fichier / dossier | Rôle |
|---|---|
| `voiture_test_arduino/voiture_test_arduino.ino` | Croquis Arduino **prêt à téléverser** (Arduino IDE) pour tester la télécommande sans mBlock. Équivalent du code généré par l'extension mBlock pour un programme « 8 directions + relâchement + phare ». |
| `extension/voiture_stage.mext` | Extension **mBlock 5 « Voiture » v2.1.2** (installation par glisser-déposer dans mBlock 5 PC Windows/macOS). |
| `extension/voiture_stage_builder.mext` | Paquet projet **importable dans mBlock Extension Builder** (`https://ext.mblock.cc`, bouton « Importer des données ») pour mBlock Web / publication. Généré par `source/build_builder.py`. |
| `extension/source/` | Sources de l'extension (runtime C++, bundle JS, icônes, `build.py`, `build_builder.py`, tests). |
| `Cablage_voiture_L298N.pdf` | Fiche de câblage de la voiture (matériel, L298N, alimentation 6 × AA, HC-06, phare D13, check-list). |

L'application Android, son mode d'emploi et ses tests sont à la racine du dépôt
(`README.md`, `app/`).

## Câblage (référence : croquis `05_voiture_finale` du stage)

| Fonction | Broche Arduino Uno |
|---|---|
| HC-06 TXD → RX Arduino (SoftwareSerial RX) | D11 |
| Arduino TX → HC-06 RXD (SoftwareSerial TX) | D10, via pont diviseur 1 kΩ / 2 kΩ |
| ENA (PWM moteurs, côté gauche) | D6 |
| ENB (PWM moteurs, côté droit) | D5 |
| IN1 / IN2 (sens côté gauche) | D4 / D12 |
| IN3 / IN4 (sens côté droit) | D7 / D8 |
| Phare : D13 → résistance 220–330 Ω → anode LED, cathode → GND | D13 (la LED intégrée « L » s'allume aussi) |
| Piles 6 × AA : + après interrupteur → VS du L298N ; − → GND du L298N | — |
| 5V du L298N → 5V de l'Arduino (rien sur VIN) ; GND du L298N → GND de l'Arduino | — |
| HC-06 : VCC → 5V de l'Arduino, GND → GND | — |

Cavaliers **ENA et ENB retirés** ; masse commune obligatoire ; HC-06 à 9600 bauds
(PIN 1234 par défaut).

> **Attention :** `Cablage_voiture_L298N.pdf` décrit encore l'ancien câblage (ENA D5,
> ENB D6, HC-06 sur D10/D11, piles sur VIN). Le tableau ci-dessus fait foi : c'est celui
> du croquis de test et de l'extension mBlock v2.1.2.

## Protocole (texte, lignes terminées par `\n`, 9600 bauds 8N1)

- **Téléphone → voiture** : `F` (avant), `B` (arrière), `L` (gauche/pivot), `R`
  (droite/pivot), `FL`, `FR`, `BL`, `BR` (diagonales), `S` (stop), `PING` (heartbeat),
  `LED:1` / `LED:0` (bouton phare). `SPD:…` n'est plus envoyé et serait ignoré : la
  vitesse est fixée par le programme mBlock (ou par le croquis de test).
- **Voiture → téléphone** : `STATE:<mode>,<vitesse_estimée_cm_s>,<led>` (ex. `STATE:F,25,0`).
  Vitesse estimée de 0 à 43 cm/s (0,00 à 0,43 m/s), affichée en m/s par l'application.
- **Sécurité** : sans ligne valide pendant 500 ms, la voiture arrête les moteurs. Pendant
  qu'une direction est tenue, l'application envoie `PING` toutes les 200 ms (heartbeat).
- **Phare** : le bouton de l'app est une bascule (`LED:1` / `LED:0`). Côté voiture, les
  blocs `quand le bouton phare est appuyé` + `inverser le phare` (ou `allumer` /
  `éteindre le phare`) pilotent la LED D13.

## Tester tout de suite avec Arduino IDE (sans mBlock)

1. Ouvrir `voiture_test_arduino/voiture_test_arduino.ino` dans Arduino IDE.
2. Choisir la carte **Arduino Uno** et le port (pilote CH340 sous Windows si besoin).
3. Téléverser (le HC-06 peut rester branché : le téléversement passe par D0/D1).
4. Allumer la voiture, associer le HC-06 au téléphone, ouvrir l'app → **Connecter**.
5. Roues en l'air : tester les 8 directions, le relâchement et le phare.

Valeurs pré-remplies dans le croquis (modifiables dans les fonctions
`voitureBoutonHandler…`) :

| Direction | Puissances (gauche / droit) | Télémétrie attendue | Jauge |
|---|---|---|---|
| `F` | 150 / 150 | `STATE:F,25,0` | 0,25 m/s |
| `B` | −150 / −150 | `STATE:B,25,0` | 0,25 m/s |
| `L` / `R` | −150 / 150 et 150 / −150 | `STATE:L,25,0` / `STATE:R,25,0` | 0,25 m/s |
| `FL` / `FR` | 100 / 150 et 150 / 100 | `STATE:FL,21,0` / `STATE:FR,21,0` | 0,21 m/s |
| `BL` / `BR` | −80 / −200 et −200 / −80 | `STATE:BL,24,0` / `STATE:BR,24,0` | 0,24 m/s |
| `S` | arrêt | `STATE:S,0,0` | 0,00 m/s |
| `LED:1` / `LED:0` | bascule LED D13 | `STATE:…,1` / `STATE:…,0` | — |

Le croquis a été compilé avec succès pour `arduino:avr:uno` (Arduino AVR core 1.8.8) :
5 060 octets de flash (15 %), 295 octets de RAM statique (14 %).

## Utiliser l'extension mBlock « Voiture » v2.1.2 (blocs programmés par les jeunes)

> **mBlock 5 PC (Windows ou macOS) est nécessaire** pour installer l'extension locale
> `.mext` par glisser-déposer. La version web (ide.mblock.cc) ne permet pas d'installer une
> extension locale ; elle ne propose que les extensions publiées. Il n'existe pas de version
> PC native de mBlock 5 pour Linux.

1. Télécharger mBlock 5 PC : <https://mblock.cc/download> (accepter le pilote CH340).
2. Ouvrir mBlock → **Appareils** → **+** → **Arduino Uno** → **OK**.
3. Passer en mode **Upload** (Téléverser).
4. Glisser-déposer `extension/voiture_stage.mext` dans la fenêtre mBlock.
5. Cliquer sur **`+ extension`** → **Voiture** → **Ajouter** : la catégorie bleue **Voiture**
   apparaît avec 16 blocs (8 directions, relâché, phare, 2 moteurs, arrêt, 3 blocs phare).
6. Programmer les chapeaux, par exemple :
   - `quand le bouton haut est appuyé` → `moteur gauche : puissance (150)` + `moteur droit : puissance (150)`
   - `quand les boutons haut + gauche sont appuyés` → 100 / 150
   - `quand le bouton est relâché` → `arrêter les moteurs`
   - `quand le bouton phare est appuyé` → `inverser le phare (allumé ↔ éteint)`
7. Brancher l'Uno en USB, cliquer sur **Téléverser**. Le bouton **`</>`** affiche le code
   Arduino C généré (même structure que `voiture_test_arduino.ino`).

### Reconstruire / modifier l'extension

Les sources sont dans `extension/source/` :

```bash
cd arduino/extension/source
python3 build.py                    # régénère build/voiture_stage/index.js
PYTHONPATH=... python3 tests/check_bundle.py   # test du bundle JS (QuickJS)
bash tests/run_tests.sh             # tests C++ du runtime (mocks) + motif de code généré
```

Le `.mext` généré se trouve alors dans `dist/voiture_stage.mext` ; le glisser dans mBlock 5 PC
(le dossier `build/voiture_stage/` est le contenu du `.mext` décompressé).

### Importer / publier dans Extension Builder (mBlock Web, Linux)

`voiture_stage.mext` est un paquet « client » (manifest + code compilé) : Extension Builder
le refuse (« data import is not supported in this package »). Pour mBlock Web ou pour
publier l'extension, il faut le paquet projet `voiture_stage_builder.mext` (qui contient
`data.bak/` et `src/`) à importer via **Importer des données** dans `https://ext.mblock.cc` :

```bash
cd arduino/extension/source
python3 build_builder.py   # régénère ../voiture_stage_builder.mext
```

Le fichier versionné est `extension/voiture_stage_builder.mext` ; le dossier de travail
`source/build_builder/` est ignoré par git.

## Sources

- Runtime C++ de l'extension : `extension/source/runtime/Voiture.h` et `Voiture.cpp`
  (broches, réception des lignes, 8 directions, phare, chien de garde, vitesse estimée,
  télémétrie).
- Blocs, traductions et générateur mBlock : `extension/source/js/voiture_bundle.js`.
- Tests : `extension/source/tests/` (75 vérifications du runtime avec mocks Arduino,
  motif de code généré, bundle JS sous QuickJS).

## Limites connues

- L'extension mBlock et le croquis n'ont pas encore été testés sur une vraie voiture
  (HC-06 + Uno) au moment de leur ajout : le croquis compile pour Uno, le runtime passe ses
  tests sur PC avec des mocks, l'application passe ses 37 tests unitaires.
- La vitesse affichée est une **estimation théorique** (moteur TT 125 tr/min, roue Ø 66 mm,
  proportionnalité à la PWM, moyenne des deux côtés) : il n'y a pas de capteur de roues.
- Une seule voiture / un seul téléphone à la fois (Bluetooth classique SPP, Android).
