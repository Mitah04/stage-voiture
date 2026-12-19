# Toy Car Controller

Application Android (Kotlin + Jetpack Compose) pour piloter une voiture Arduino par Bluetooth
(HC-05 / HC-06, Bluetooth Classique SPP). Interface entièrement en français.

> **Phase actuelle :** l'interface de contrôle complète + le transport Bluetooth réel
> (`BluetoothCarLink`) et un mode démo (`MockCarLink`). Le firmware Arduino et l'intégration
> Scratch viendront dans les phases suivantes.

## Aperçu

Interface **paysage plein écran** façon manette de jeu, pensée pour être tenue à deux mains :

- **Côté gauche (pouce gauche)** : **joystick virtuel** rond avec chevrons directionnels et
  **8 directions** : avant (`F`), arrière (`B`), gauche (`L`), droite (`R`) et les diagonales
  `FL`, `FR`, `BL`, `BR`. Chaque direction occupe un secteur de 45° autour du centre ;
  zone morte de 30 % au repos. Le pouce revient au centre avec un ressort quand on relâche,
  ce qui arrête la voiture.
- **Côté droit** :
  - **Jauge circulaire** façon compteur de vitesse affichant la vitesse actuelle en %
    (0 → 100). L'arc change de couleur selon le niveau : vert → ambre → rouge.
  - **Bouton ACCÉLÉRER** vert arcade (maintenir enfoncé) : la voiture roule à la vitesse de
    base de **50 %** quand le joystick est engagé ; maintenir **ACCÉLÉRER** fait monter la
    vitesse de **+5 % toutes les 150 ms** jusqu'à **100 %** (environ 1,5 s). Relâcher le
    bouton fait redescendre la vitesse à 50 % pendant que la voiture continue d'avancer.
    Relâcher le joystick arrête la voiture et remet la vitesse à 0.
  - **Valeur « Moteur »** : pourcentage réellement appliqué, renvoyé par la voiture
    (`STATE:...`).
  - **Bouton PHARE** rond arcade qui s'allume en ambre quand la LED est active.
  - C'est un niveau de puissance (pas de capteur de roues), pas un régime moteur mesuré ni
    des km/h réels.
- **Barre du haut** : pastille de statut (toucher = feuille de connexion) et bouton
  **Journal** qui affiche en surimpression les commandes envoyées et les messages reçus.
- **Sécurité** : arrêt automatique quand on relâche un bouton, quand l'application passe en
  arrière-plan ou quand la liaison Bluetooth est perdue.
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
3. Tester le joystick (à gauche), le bouton ACCÉLÉRER, le phare et la jauge : glisser le
   joystick en haut envoie `SPD:128` puis `F` (vitesse 50 %, stable) ; maintenir
   **ACCÉLÉRER** fait monter la jauge jusqu'à 100 % ; le relâcher la fait redescendre à 50 % ;
   glisser en diagonale envoie `FL`, `FR`, `BL` ou `BR`. Relâcher le joystick envoie `SPD:0`
   puis `S`. Le simulateur répond comme la voiture (`STATE:<mode>,<pwm>,<led>` toutes les
   500 ms et après chaque commande).

## Connexion Bluetooth réelle (HC-05 / HC-06)

1. Alimenter le module HC-05/HC-06 (3,6–6 V sur la broche VCC ; niveau logique 3,3 V).
2. Dans les réglages Bluetooth du téléphone, **associer** le module (code PIN `1234` ou
   `0000`, selon le module). Le module doit être configuré à **9600 bauds** (réglage
   d'usine habituel).
3. Ouvrir l'application → pastille de statut → autoriser **Bluetooth** si demandé
   (Android 12+).
4. Sélectionner l'appareil dans la liste **Bluetooth (HC-05 / HC-06)** et toucher
   **Connecter**.

L'application ne fait pas de scan : elle liste uniquement les appareils déjà associés, ce
qui évite les permissions de localisation.

### Câblage prévu (Uno R3 + HC-05 + driver moteur)

| Fonction | Broche Uno |
|---|---|
| HC-05 TX → RX Arduino | D2 (SoftwareSerial RX) |
| Arduino TX → HC-05 RX | D3 via pont diviseur 1 kΩ / 2 kΩ |
| ENA / ENB (PWM moteurs) | D9 / D10 |
| IN1–IN4 (sens moteurs) | D4, D5, D6, D7 |
| LED (+ résistance) | D13 |
| GND | GND commun (Arduino, driver, batterie, HC-05) |

> Le firmware Arduino qui implémente ce protocole n'est pas encore dans ce dépôt.

## Protocole (texte, une ligne par message, 9600 bauds, 8N1)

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
| `SPD:<0-255>` | Réglage PWM des moteurs (0 % → 0, 50 % → 128, 100 % → 255) |
| `LED:1` / `LED:0` | Phare allumé / éteint |

**Voiture → téléphone**

| Message | Effet |
|---|---|
| `STATE:<mode>,<pwm>,<led>` | Télémétrie, ex. `STATE:F,153,1` (mode, PWM 0–255, LED 0/1) |

À la connexion, l'application envoie immédiatement `SPD:0` et `LED:` pour aligner la
voiture sur les réglages affichés. Quand le joystick engage une direction, elle envoie
`SPD:128` (50 %) puis la direction ; si **ACCÉLÉRER** est maintenu, `SPD:` augmente de 5 %
(≈ 13 PWM) toutes les 150 ms jusqu'à 255 (`SPD:255`). Quand on relâche **ACCÉLÉRER**, `SPD:`
redescend par pas de 5 % jusqu'à 50 %. Au relâchement du joystick, elle envoie `SPD:0` puis
`S`. Les commandes sont terminées par `\n`.

## Architecture du code

```
app/src/main/java/com/toycar/controller/
├── MainActivity.kt
├── car/
│   ├── CarCommand.kt        # Directions + commandes + encodage protocole (SPD, PWM)
│   ├── CarTelemetry.kt      # Décodage de STATE:<mode>,<pwm>,<led>
│   ├── CarLink.kt           # Interface de transport (connection, telemetry, log)
│   ├── MockCarLink.kt       # Voiture simulée (mode démo + tests)
│   └── BluetoothCarLink.kt  # Vrai lien HC-05 (Bluetooth SPP / RFCOMM)
├── controller/
│   └── ControllerViewModel.kt  # État UI + logique (appui/relâchement, arrêt sécurité…)
└── ui/
    ├── ControllerRoute.kt   # Connexion ViewModel ↔ écran + cycle de vie
    ├── ControllerScreen.kt  # Manette paysage : gauche (pavé) / droit (jauge, phare, levier)
    ├── ConnectionSheet.kt   # Feuille de connexion (démo, permission, appareils appairés)
    ├── Joystick.kt          # Joystick virtuel (zone morte, axe dominant, retour au centre)
    ├── ThrottleGauge.kt     # Jauge circulaire néon de vitesse 0–100 %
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

- Tests unitaires : `app/build/reports/tests/testDebugUnitTest/index.html` (23 tests :
  protocole, encodage PWM, télémétrie, logique du contrôleur, arrêt sécurité, changement de
  liaison).
- APK de debug : `app/build/outputs/apk/debug/app-debug.apk`
  (copie pratique : `dist/toy-car-controller-debug.apk`).
- Installation sur un téléphone branché en USB :
  `adb install -r dist/toy-car-controller-debug.apk`.

Sur cette machine, l'outillage a été installé localement : JDK 17 dans
`~/.local/opt/jdk-17.0.21.1+2` et SDK Android dans `~/Android/Sdk`.

## Limites connues / suite

- **Pas encore de firmware Arduino** : `BluetoothCarLink` est prêt et compile, mais il faut
  le croquis Arduino qui répond au protocole ci-dessus pour piloter une vraie voiture.
- **Non testé sur un vrai HC-05** : le code SPP (appairage, socket RFCOMM, lecture de
  lignes) est complet mais n'a pas encore été validé avec le matériel.
- **Une seule voiture / un seul téléphone à la fois** (Bluetooth Classique).
- **Pas encore de Scratch/S4A** : la logique de contrôle est dans l'application Kotlin.
- **Accélérateur ≠ RPM** : la jauge affiche le niveau de puissance envoyé aux moteurs.
