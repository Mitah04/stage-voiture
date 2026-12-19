# Toy Car Controller

Application Android (Kotlin + Jetpack Compose) pour piloter une voiture Arduino par Bluetooth
(HC-05 / HC-06, Bluetooth Classique SPP). Interface entièrement en français.

> **Phase actuelle :** l'interface de contrôle complète, le transport Bluetooth réel
> (`BluetoothCarLink`) et le mode démo (`MockCarLink`). Le firmware Arduino de la voiture est
> fourni par l'extension mBlock **« Voiture » v2.1.0** (côté voiture, avec les blocs que les
> jeunes programment).
>
> **Partie voiture (Arduino)** : dossier [`arduino/`](arduino/README.md) — croquis Arduino de
> test prêt à téléverser (`arduino/voiture_test_arduino/`), extension mBlock
> (`arduino/extension/voiture_stage.mext` + sources) et fiche de câblage PDF.

## Aperçu

Interface **paysage plein écran** façon manette de jeu, pensée pour être tenue à deux mains :

- **Côté gauche (pouce gauche)** : **joystick virtuel** rond avec chevrons directionnels et
  **8 directions** : avant (`F`), arrière (`B`), gauche (`L`), droite (`R`) et les diagonales
  `FL`, `FR`, `BL`, `BR` (deux directions engagées en même temps). Chaque direction occupe un
  secteur de 45° autour du centre ; zone morte de 30 % au repos. Le pouce revient au centre
  avec un ressort quand on relâche, ce qui arrête la voiture.
- **La vitesse n'est pas gérée par l'application** : il n'y a plus de bouton ACCÉLÉRER ni de
  commande `SPD:`. La puissance des moteurs est choisie par les **blocs mBlock** que les
  jeunes programment dans la voiture (blocs `moteur gauche / moteur droit : puissance (…)`).
  L'application n'envoie que la direction, le stop, l'état du phare et un **heartbeat**.
- **Côté droit** :
  - **Jauge circulaire** affichant la **vitesse estimée en m/s** (0,00 → 0,43 m/s ; échelle
    de la jauge 0 à 0,50 m/s, affichage avec virgule et 2 décimales). L'arc change de couleur
    selon le niveau : vert → ambre → rouge. La valeur vient de la **télémétrie** envoyée par
    la voiture (`STATE:<mode>,<vitesse_cm_s>,<led>`).
  - **Valeur « Vitesse estimée »** : même valeur, en m/s, avec l'unité (« 0,25 m/s »), ou « — »
    tant qu'aucune télémétrie n'est reçue.
  - **Bouton PHARE** rond arcade qui s'allume en ambre quand le phare est activé. Bouton à
    bascule : un appui envoie `LED:1`, l'appui suivant `LED:0`. Côté voiture, les jeunes
    allument/éteignent la LED (D13) avec leurs blocs phare.
  - **Vitesse estimée, pas mesurée** : la voiture calcule une estimation théorique à partir
    des puissances des blocs (moteur TT 1:48 donné pour 125 tr/min, roue Ø 66 mm → 0,43 m/s
    au maximum ; moyenne des deux côtés en valeur absolue). Ce n'est pas un capteur de roues
    ni des km/h réels.
- **Barre du haut** : pastille de statut (toucher = feuille de connexion) et bouton
  **Journal** qui affiche en surimpression les commandes envoyées et les messages reçus
  (les heartbeats `PING` ne sont pas affichés pour ne pas inonder le journal).
- **Heartbeat** : tant qu'une direction est engagée, l'application envoie `PING` toutes les
  **200 ms**. La voiture arrête les moteurs si elle ne reçoit plus aucune ligne valide
  pendant **500 ms** : c'est la sécurité en cas de perte de liaison Bluetooth (l'application
  ne peut plus envoyer `S` après la coupure).
- **Sécurité** : arrêt automatique (`S`) quand on relâche le joystick, quand l'application
  passe en arrière-plan ou quand on change de liaison ; le heartbeat est arrêté en même temps.
- **Mode immersif** : les barres système sont masquées (un glissement depuis le bord les
  fait réapparaître temporairement).

## Statuts

| Pastille | Signification |
|---|---|
| `Déconnecté` | Aucune voiture connectée |
| `Connexion…` | Connexion en cours |
| `Mode démo` | Simulateur interne connecté (aucun matériel requis) |
| `Connecté` | Module HC-05/HC-06 connecté |
| `Échec connexion` | La dernière tentative a échoué (détail dans la feuille « Connexion ») |

Touchez la pastille pour ouvrir la feuille **Connexion**.

## Mode démo

1. Lancer l'application, toucher la pastille de statut.
2. Choisir **Démarrer la démo**.
3. Tester le joystick (à gauche), le phare et la jauge : glisser le joystick en haut envoie
   `F` (puis `PING` toutes les 200 ms) ; le simulateur répond `STATE:F,25,0` (25 cm/s, soit
   0,25 m/s) ; en diagonale `FL`/`FR` → `STATE:FL,21,0` / `STATE:FR,21,0` (0,21 m/s) ;
   `BL`/`BR` → `STATE:BL,24,0` (0,24 m/s) ; relâcher envoie `S` et le simulateur répond
   `STATE:S,0,0`. Le bouton PHARE envoie `LED:1`/`LED:0` et le simulateur renvoie
   `STATE:…,1` / `STATE:…,0`. Le simulateur envoie aussi sa télémétrie toutes les 500 ms
   pendant un mouvement. Les pings `PING` ne changent rien.

## Connexion Bluetooth réelle (HC-05 / HC-06)

1. Alimenter le module HC-05/HC-06 (3,6–6 V sur la broche VCC ; niveau logique 3,3 V).
2. Dans les réglages Bluetooth du téléphone, **associer** le module (code PIN `1234` ou
   `0000`, selon le module). Le module doit être configuré à **9600 bauds** (réglage
   d'usine habituel du HC-06).
3. Ouvrir l'application → pastille de statut → autoriser **Bluetooth** si demandé
   (Android 12+).
4. Sélectionner l'appareil dans la liste **Bluetooth (HC-05 / HC-06)** et toucher
   **Connecter**.

L'application ne fait pas de scan : elle liste uniquement les appareils déjà associés, ce
qui évite les permissions de localisation.

### Câblage prévu (Uno R3 + HC-06 + L298N, côté voiture)

| Fonction | Broche Uno |
|---|---|
| HC-06 TXD → RX Arduino (SoftwareSerial RX) | D10 |
| Arduino TX → HC-06 RXD (SoftwareSerial TX) | D11, via pont diviseur 1 kΩ / 2 kΩ |
| ENA (PWM moteurs, côté gauche) | D5 |
| ENB (PWM moteurs, côté droit) | D6 |
| IN1 / IN2 (sens côté gauche) | D7 / D8 |
| IN3 / IN4 (sens côté droit) | D4 / D12 |
| Phare : LED + résistance 220–330 Ω vers GND | D13 (la LED intégrée de la carte s'allume aussi) |
| GND | GND commun (Arduino, L298N, batterie, HC-06) |

Le firmware Arduino qui implémente ce protocole est fourni par l'extension mBlock
**« Voiture » v2.1.0** côté voiture (elle génère et téléverse le croquis Arduino). Elle
fournit aux jeunes les blocs des 8 directions, du moteur gauche/droit, du phare et du
relâchement.

## Protocole (texte, une ligne par message terminée par `\n`, 9600 bauds, 8N1)

**Téléphone → voiture**

| Message | Effet |
|---|---|
| `F` | Avant |
| `B` | Arrière |
| `L` | Gauche (pivot) |
| `R` | Droite (pivot) |
| `FL` | Avant-gauche |
| `FR` | Avant-droite |
| `BL` | Arrière-gauche |
| `BR` | Arrière-droite |
| `S` | Stop |
| `PING` | Heartbeat (réveille le chien de garde de la voiture, sans autre effet) |
| `LED:1` / `LED:0` | Bouton phare : allumé / éteint (les jeunes pilotent la LED avec leurs blocs) |

> Il n'y a plus de commande de vitesse (`SPD:…`) : la vitesse est fixée par le programme
> mBlock de la voiture. Si une ancienne version envoyait encore `SPD:…`, la voiture
> l'ignore.

**Voiture → téléphone**

| Message | Effet |
|---|---|
| `STATE:<mode>,<vitesse_estimée_cm_s>,<led>` | Télémétrie, ex. `STATE:F,25,0` (mode, vitesse estimée 0–43 cm/s, LED physique 0/1) |

La voiture envoie `STATE:` après chaque changement d'état (direction, stop, phare, arrêt de
sécurité) et toutes les 500 ms pendant un mouvement. L'application convertit les cm/s en m/s
(÷ 100) pour la jauge. À la connexion, l'application envoie `LED:0` (ou l'état courant du
bouton phare) et rien d'autre ; au premier mouvement, elle envoie la direction puis un
`PING` toutes les 200 ms ; au relâchement, elle envoie `S` et arrête les pings.

## Architecture du code

```
app/src/main/java/com/toycar/controller/
├── MainActivity.kt
├── car/
│   ├── CarCommand.kt        # Directions + Ping + LED, encodage protocole
│   ├── CarTelemetry.kt      # Décodage de STATE:<mode>,<cm/s>,<led> + conversion en m/s
│   ├── CarLink.kt           # Interface de transport (connection, telemetry, log)
│   ├── MockCarLink.kt       # Voiture simulée (mode démo + tests)
│   └── BluetoothCarLink.kt  # Vrai lien HC-05 (Bluetooth SPP / RFCOMM)
├── controller/
│   └── ControllerViewModel.kt  # État UI, heartbeat PING, arrêt sécurité…
└── ui/
    ├── ControllerRoute.kt   # Connexion ViewModel ↔ écran + cycle de vie
    ├── ControllerScreen.kt  # Manette paysage : gauche (joystick) / droit (jauge, phare)
    ├── ConnectionSheet.kt   # Feuille de connexion (démo, permission, appareils appairés)
    ├── Joystick.kt          # Joystick virtuel (zone morte, 8 secteurs, retour au centre)
    ├── SpeedGauge.kt        # Jauge circulaire de vitesse estimée (m/s)
    └── theme/Theme.kt
```

L'interface ne dépend que de l'interface `CarLink` : le mode démo et le vrai Bluetooth sont
interchangeables. Pour brancher un autre transport plus tard, il suffit d'implémenter
`CarLink`.

## Construire et tester

Prérequis : JDK 17 et le SDK Android (plateforme 35, build-tools 35). Avec Android Studio,
ouvrir simplement le dossier du projet.

En ligne de commande :

```bash
export JAVA_HOME=/chemin/vers/jdk-17
export ANDROID_HOME=$HOME/Android/Sdk
./gradlew testDebugUnitTest assembleDebug
```

- Tests unitaires : `app/build/reports/tests/testDebugUnitTest/index.html` (37 tests :
  protocole et télémétrie, logique du contrôleur — heartbeat `PING`, arrêt, phare,
  changement de liaison, perte de connexion, télécommande simulée — et directions du
  joystick).
- APK de debug : `app/build/outputs/apk/debug/app-debug.apk`
  (copie pratique : `dist/toy-car-controller-debug.apk`).
- Installation sur un téléphone branché en USB :
  `adb install -r dist/toy-car-controller-debug.apk`.

## Limites connues / suite

- **Non testé sur un vrai HC-05/HC-06** : le code SPP (appairage, socket RFCOMM, lecture de
  lignes) est complet mais n'a pas encore été validé avec le matériel.
- **Vitesse estimée, pas mesurée** : la voiture n'a pas de capteur de roues ; la valeur
  affichée est une estimation théorique calculée par l'extension mBlock à partir des
  puissances (0,43 m/s max). Un vrai capteur (fourche optique sur une roue) pourrait la
  remplacer plus tard côté voiture.
- **Le phare** n'a d'effet que si les jeunes ont programmé le bloc `quand le bouton phare
  est appuyé` (avec `inverser le phare`, `allumer le phare` ou `éteindre le phare`) dans le
  programme mBlock de la voiture.
- **Une seule voiture / un seul téléphone à la fois** (Bluetooth Classique).
- **Firmware Arduino** : hors de ce dépôt, fourni par l'extension mBlock « Voiture »
  v2.1.0 côté voiture.
