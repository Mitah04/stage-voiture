/*
 * voiture_test_arduino.ino
 * ---------------------------------------------------------------------------
 * Programme de test PRÊT À TÉLÉVERSER dans l'Arduino Uno (Arduino IDE)
 * pour tester la télécommande Android (app « Toy Car Controller » v0.2.0)
 * SANS passer par mBlock.
 *
 * C'est l'équivalent (dans un seul fichier) de ce que mBlock génère avec
 * l'extension mBlock « Voiture » v2.1.2 quand les jeunes programment :
 *   - les 8 directions du joystick (4 cardinales + 4 diagonales)
 *   - le relâchement (arrêt)
 *   - le bouton phare (bascule de la LED)
 * Le code de la classe Voiture et le protocole sont IDENTIQUES à ceux de
 * l'extension : on peut donc tester l'application et le câblage avec ce
 * croquis, puis refaire le même programme avec les blocs dans mBlock.
 *
 * CÂBLAGE ATTENDU (Arduino Uno R3 + L298N + HC-06 + LED phare) :
 *   ENA = D6  (PWM puissance côté gauche)   IN1 = D4, IN2 = D12 (sens gauche)
 *   ENB = D5  (PWM puissance côté droit)    IN3 = D7, IN4 = D8  (sens droit)
 *   Phare : D13 -> résistance 220-330 ohms -> anode LED ; cathode -> GND
 *           (la LED intégrée « L » de la carte s'allume aussi)
 *   HC-06 : TXD -> D11, RXD -> D10 (pont diviseur 1 k/2 k conseillé),
 *           VCC -> 5 V, GND -> GND ; 9600 bauds, PIN 1234 par défaut
 *   Piles 6 x AA : + (après interrupteur) -> VS du L298N ; - -> GND du L298N
 *   5V du L298N -> 5V de l'Arduino (rien sur VIN) ; GND du L298N -> GND Arduino
 *   Cavaliers ENA et ENB RETIRÉS. Masse commune obligatoire.
 *
 * PROTOCOLE (texte, lignes terminées par \n, 9600 bauds 8N1) :
 *   App -> voiture : F, B, L, R, FL, FR, BL, BR, S, PING (heartbeat), LED:0/1
 *                    (SPD:... est ignoré : la vitesse est fixée ci-dessous)
 *   Voiture -> app : STATE:<mode>,<vitesse_estimée_cm_s>,<led>  (ex. STATE:F,25,0)
 *   Sécurité : si aucune ligne valide n'arrive pendant 500 ms, les moteurs
 *   s'arrêtent. L'application v0.2.0 envoie PING toutes les 200 ms pendant
 *   qu'une direction est tenue.
 *
 * RÉGLAGES DES VITESSES (valeurs « des jeunes », modifiables) :
 *   avant / arrière / pivots : 150 et -150  -> 0,25 m/s estimé
 *   diagonales avant          : 100 / 150   -> 0,21 m/s estimé
 *   diagonales arrière        : -80 / -200  -> 0,24 m/s estimé
 */

#include <Arduino.h>
#include <SoftwareSerial.h>

// ===========================================================================
// Partie 1 — Runtime « Voiture » (identique à runtime/Voiture.h + .cpp)
// ===========================================================================

#define VOITURE_PIN_ENA 6
#define VOITURE_PIN_ENB 5
#define VOITURE_PIN_IN1 4
#define VOITURE_PIN_IN2 12
#define VOITURE_PIN_IN3 7
#define VOITURE_PIN_IN4 8
#define VOITURE_PIN_PHARE 13

#define VOITURE_BT_RX 11
#define VOITURE_BT_TX 10
#define VOITURE_BT_BAUD 9600

#define VOITURE_TIMEOUT_MS 500UL
#define VOITURE_TELEMETRIE_MS 500UL
#define VOITURE_VMAX_MM_S 432UL   // 125 tr/min, roue de 66 mm : 431,97 mm/s

#define VOITURE_MAX_BOUTONS 16
#define VOITURE_MAX_RELACHE 4
#define VOITURE_MAX_PHARE 4
#define VOITURE_LIGNE_MAX 24

// Port série logiciel pour le HC-06 (D11 = RX, D10 = TX).
// D0/D1 restent libres pour l'USB (téléversement Arduino IDE).
static SoftwareSerial bt(VOITURE_BT_RX, VOITURE_BT_TX);

// Libellés des modes, indexés par _mode (0 = S, 1 = F, ..., 8 = BR).
static const char *const MODES[] = { "S", "F", "B", "L", "R", "FL", "FR", "BL", "BR" };

class Voiture {
public:
  Voiture();
  void begin();
  void loop();

  void moteurGauche(int puissance);
  void moteurDroit(int puissance);
  void arreter();

  void allumerPhare();
  void eteindrePhare();
  void inverserPhare();
  bool phareAllume() const;

  void quandBouton(uint8_t bouton, void (*callback)());
  void quandRelache(void (*callback)());
  void quandPhare(void (*callback)());

  uint8_t vitesseEstimeeCmS() const;

private:
  struct BoutonHandler {
    uint8_t bouton;
    void (*callback)();
  };

  BoutonHandler _boutons[VOITURE_MAX_BOUTONS];
  uint8_t _nbBoutons;

  void (*_relache[VOITURE_MAX_RELACHE])();
  uint8_t _nbRelache;

  void (*_phare[VOITURE_MAX_PHARE])();
  uint8_t _nbPhare;

  bool _initialise;
  bool _dansLoop;
  bool _enMouvement;
  bool _ledApp;
  bool _phareAllume;

  int _puissanceGauche;
  int _puissanceDroit;
  uint8_t _mode;

  unsigned long _derniereCommande;
  unsigned long _derniereTelemetrie;

  char _rxBuf[VOITURE_LIGNE_MAX];
  uint8_t _rxLen;
  bool _rxOverflow;

  void _lireBluetooth();
  void _traiterLigne(char *ligne);
  void _commandeDirection(uint8_t bouton, uint8_t mode);
  void _commandeStop();
  void _commandeLed(bool allume);
  void _envoyerTelemetrie();
  void _mettreAJourSorties();
  void _appliquerBouton(uint8_t bouton);
  void _declencherRelache();
  void _declencherPhare();
};

Voiture::Voiture()
  : _nbBoutons(0), _nbRelache(0), _nbPhare(0), _initialise(false), _dansLoop(false),
    _enMouvement(false), _ledApp(false), _phareAllume(false), _puissanceGauche(0), _puissanceDroit(0),
    _mode(0), _derniereCommande(0), _derniereTelemetrie(0), _rxLen(0), _rxOverflow(false) {
  _rxBuf[0] = '\0';
}

void Voiture::begin() {
  if (_initialise) {
    return;
  }
  _initialise = true;

  pinMode(VOITURE_PIN_ENA, OUTPUT);
  pinMode(VOITURE_PIN_ENB, OUTPUT);
  pinMode(VOITURE_PIN_IN1, OUTPUT);
  pinMode(VOITURE_PIN_IN2, OUTPUT);
  pinMode(VOITURE_PIN_IN3, OUTPUT);
  pinMode(VOITURE_PIN_IN4, OUTPUT);
  pinMode(VOITURE_PIN_PHARE, OUTPUT);
  digitalWrite(VOITURE_PIN_PHARE, LOW);
  _phareAllume = false;

  arreter();
  bt.begin(VOITURE_BT_BAUD);
}

static int limiterPuissance(int puissance) {
  if (puissance > 255) return 255;
  if (puissance < -255) return -255;
  return puissance;
}

static int valeurAbsolue(int v) {
  return v < 0 ? -v : v;
}

static void appliquerCote(uint8_t pinIN1, uint8_t pinIN2, uint8_t pinEN, int puissance) {
  if (puissance > 0) {
    digitalWrite(pinIN1, HIGH);
    digitalWrite(pinIN2, LOW);
    analogWrite(pinEN, puissance);
  } else if (puissance < 0) {
    digitalWrite(pinIN1, LOW);
    digitalWrite(pinIN2, HIGH);
    analogWrite(pinEN, -puissance);
  } else {
    digitalWrite(pinIN1, LOW);
    digitalWrite(pinIN2, LOW);
    analogWrite(pinEN, 0);
  }
}

void Voiture::_mettreAJourSorties() {
  appliquerCote(VOITURE_PIN_IN1, VOITURE_PIN_IN2, VOITURE_PIN_ENA, _puissanceGauche);
  appliquerCote(VOITURE_PIN_IN3, VOITURE_PIN_IN4, VOITURE_PIN_ENB, _puissanceDroit);
}

void Voiture::moteurGauche(int puissance) {
  puissance = limiterPuissance(puissance);
  _puissanceGauche = puissance;
  appliquerCote(VOITURE_PIN_IN1, VOITURE_PIN_IN2, VOITURE_PIN_ENA, _puissanceGauche);
}

void Voiture::moteurDroit(int puissance) {
  puissance = limiterPuissance(puissance);
  _puissanceDroit = puissance;
  appliquerCote(VOITURE_PIN_IN3, VOITURE_PIN_IN4, VOITURE_PIN_ENB, _puissanceDroit);
}

void Voiture::arreter() {
  _puissanceGauche = 0;
  _puissanceDroit = 0;
  _mettreAJourSorties();
}

void Voiture::allumerPhare() {
  _phareAllume = true;
  digitalWrite(VOITURE_PIN_PHARE, HIGH);
  _envoyerTelemetrie();
}

void Voiture::eteindrePhare() {
  _phareAllume = false;
  digitalWrite(VOITURE_PIN_PHARE, LOW);
  _envoyerTelemetrie();
}

void Voiture::inverserPhare() {
  if (_phareAllume) {
    eteindrePhare();
  } else {
    allumerPhare();
  }
}

bool Voiture::phareAllume() const {
  return _phareAllume;
}

uint8_t Voiture::vitesseEstimeeCmS() const {
  unsigned long somme = (unsigned long)(valeurAbsolue(_puissanceGauche) + valeurAbsolue(_puissanceDroit));
  unsigned long vmm = somme * VOITURE_VMAX_MM_S / (2UL * 255UL);
  return (uint8_t)((vmm + 5UL) / 10UL);
}

void Voiture::quandBouton(uint8_t bouton, void (*callback)()) {
  if (callback == 0 || _nbBoutons >= VOITURE_MAX_BOUTONS) {
    return;
  }
  _boutons[_nbBoutons].bouton = bouton;
  _boutons[_nbBoutons].callback = callback;
  _nbBoutons++;
}

void Voiture::quandRelache(void (*callback)()) {
  if (callback == 0 || _nbRelache >= VOITURE_MAX_RELACHE) {
    return;
  }
  _relache[_nbRelache] = callback;
  _nbRelache++;
}

void Voiture::quandPhare(void (*callback)()) {
  if (callback == 0 || _nbPhare >= VOITURE_MAX_PHARE) {
    return;
  }
  _phare[_nbPhare] = callback;
  _nbPhare++;
}

void Voiture::_appliquerBouton(uint8_t bouton) {
  for (uint8_t i = 0; i < _nbBoutons; i++) {
    if (_boutons[i].bouton == bouton && _boutons[i].callback != 0) {
      _boutons[i].callback();
    }
  }
}

void Voiture::_declencherRelache() {
  for (uint8_t i = 0; i < _nbRelache; i++) {
    if (_relache[i] != 0) {
      _relache[i]();
    }
  }
}

void Voiture::_declencherPhare() {
  for (uint8_t i = 0; i < _nbPhare; i++) {
    if (_phare[i] != 0) {
      _phare[i]();
    }
  }
}

void Voiture::_envoyerTelemetrie() {
  _derniereTelemetrie = millis();
  bt.print("STATE:");
  bt.print(MODES[_mode]);
  bt.print(',');
  bt.print((int)vitesseEstimeeCmS());
  bt.print(',');
  bt.print(_phareAllume ? 1 : 0);
  bt.write('\n');
}

static bool ligneEgale(const char *ligne, const char *commande) {
  while (*ligne != '\0' && *commande != '\0') {
    if (*ligne != *commande) return false;
    ligne++;
    commande++;
  }
  return *ligne == '\0' && *commande == '\0';
}

static bool ligneCommencePar(const char *ligne, const char *prefixe) {
  while (*prefixe != '\0') {
    if (*ligne != *prefixe) return false;
    ligne++;
    prefixe++;
  }
  return true;
}

void Voiture::_commandeDirection(uint8_t bouton, uint8_t mode) {
  bool etaitEnMouvement = _enMouvement;
  uint8_t ancienMode = _mode;
  _enMouvement = true;
  _mode = mode;
  _appliquerBouton(bouton);
  if (!etaitEnMouvement || ancienMode != mode) {
    _envoyerTelemetrie();
  }
}

void Voiture::_commandeStop() {
  bool etaitEnMouvement = _enMouvement;
  bool change = etaitEnMouvement || _mode != 0;
  _enMouvement = false;
  _mode = 0;
  arreter();
  if (etaitEnMouvement) {
    _declencherRelache();
  }
  if (change) {
    _envoyerTelemetrie();
  }
}

void Voiture::_commandeLed(bool allume) {
  if (allume != _ledApp) {
    _ledApp = allume;
    _declencherPhare();
  }
}

void Voiture::_traiterLigne(char *ligne) {
  while (*ligne == ' ' || *ligne == '\t') ligne++;
  size_t n = 0;
  while (ligne[n] != '\0') n++;
  while (n > 0 && (ligne[n - 1] == ' ' || ligne[n - 1] == '\t')) {
    ligne[n - 1] = '\0';
    n--;
  }
  if (n == 0) {
    return;
  }
  for (size_t i = 0; i < n; i++) {
    if (ligne[i] >= 'a' && ligne[i] <= 'z') {
      ligne[i] = (char)(ligne[i] - 'a' + 'A');
    }
  }

  if (ligneEgale(ligne, "F")) {
    _derniereCommande = millis();
    _commandeDirection(0, 1);
  } else if (ligneEgale(ligne, "B")) {
    _derniereCommande = millis();
    _commandeDirection(1, 2);
  } else if (ligneEgale(ligne, "L")) {
    _derniereCommande = millis();
    _commandeDirection(2, 3);
  } else if (ligneEgale(ligne, "R")) {
    _derniereCommande = millis();
    _commandeDirection(3, 4);
  } else if (ligneEgale(ligne, "FL")) {
    _derniereCommande = millis();
    _commandeDirection(4, 5);
  } else if (ligneEgale(ligne, "FR")) {
    _derniereCommande = millis();
    _commandeDirection(5, 6);
  } else if (ligneEgale(ligne, "BL")) {
    _derniereCommande = millis();
    _commandeDirection(6, 7);
  } else if (ligneEgale(ligne, "BR")) {
    _derniereCommande = millis();
    _commandeDirection(7, 8);
  } else if (ligneEgale(ligne, "S")) {
    _derniereCommande = millis();
    _commandeStop();
  } else if (ligneEgale(ligne, "PING")) {
    _derniereCommande = millis();
  } else if (ligneCommencePar(ligne, "SPD:")) {
    // La vitesse n'est plus pilotée par l'application : commande ignorée.
    _derniereCommande = millis();
  } else if (ligneCommencePar(ligne, "LED")) {
    _derniereCommande = millis();
    const char *valeur = ligne + 3;
    if (*valeur == ':') valeur++;
    if (*valeur == '1') {
      _commandeLed(true);
    } else if (*valeur == '0') {
      _commandeLed(false);
    }
  }
}

void Voiture::_lireBluetooth() {
  while (bt.available() > 0) {
    char c = (char)bt.read();
    if (c == '\r') {
      continue;
    }
    if (c == '\n') {
      _rxBuf[_rxLen] = '\0';
      if (!_rxOverflow) {
        _traiterLigne(_rxBuf);
      }
      _rxLen = 0;
      _rxOverflow = false;
      continue;
    }
    if (_rxLen < (VOITURE_LIGNE_MAX - 1)) {
      _rxBuf[_rxLen++] = c;
    } else {
      _rxOverflow = true;
    }
  }
}

void Voiture::loop() {
  if (!_initialise) {
    begin();
  }
  if (_dansLoop) {
    return;
  }
  _dansLoop = true;

  _lireBluetooth();

  if (_enMouvement && (millis() - _derniereCommande > VOITURE_TIMEOUT_MS)) {
    _enMouvement = false;
    _mode = 0;
    arreter();
    _declencherRelache();
    _envoyerTelemetrie();
  }

  if (_enMouvement && (millis() - _derniereTelemetrie >= VOITURE_TELEMETRIE_MS)) {
    _envoyerTelemetrie();
  }

  _dansLoop = false;
}

// ===========================================================================
// Partie 2 — Programme « des jeunes » (ce que mBlock génère à partir des blocs)
// ===========================================================================
// Chaque fonction ci-dessous correspond à un bloc-chapeau de l'extension :
//   bouton 0 = F (haut)        bouton 1 = B (bas)
//   bouton 2 = L (gauche)      bouton 3 = R (droite)
//   bouton 4 = FL (haut+gauche) bouton 5 = FR (haut+droite)
//   bouton 6 = BL (bas+gauche)  bouton 7 = BR (bas+droite)

Voiture voiture;

void voitureBoutonHandler0() {   // quand le bouton haut est appuyé (F)
  voiture.moteurGauche(150);
  voiture.moteurDroit(150);
}

void voitureBoutonHandler1() {   // quand le bouton bas est appuyé (B)
  voiture.moteurGauche(-150);
  voiture.moteurDroit(-150);
}

void voitureBoutonHandler2() {   // quand le bouton gauche est appuyé (L, pivot)
  voiture.moteurGauche(-150);
  voiture.moteurDroit(150);
}

void voitureBoutonHandler3() {   // quand le bouton droite est appuyé (R, pivot)
  voiture.moteurGauche(150);
  voiture.moteurDroit(-150);
}

void voitureBoutonHandler4() {   // quand les boutons haut + gauche sont appuyés (FL)
  voiture.moteurGauche(100);
  voiture.moteurDroit(150);
}

void voitureBoutonHandler5() {   // quand les boutons haut + droite sont appuyés (FR)
  voiture.moteurGauche(150);
  voiture.moteurDroit(100);
}

void voitureBoutonHandler6() {   // quand les boutons bas + gauche sont appuyés (BL)
  voiture.moteurGauche(-80);
  voiture.moteurDroit(-200);
}

void voitureBoutonHandler7() {   // quand les boutons bas + droite sont appuyés (BR)
  voiture.moteurGauche(-200);
  voiture.moteurDroit(-80);
}

void voitureRelacheHandler8() {  // quand le bouton est relâché (S)
  voiture.arreter();
}

void voiturePhareHandler9() {    // quand le bouton phare est appuyé (LED:1 / LED:0)
  voiture.inverserPhare();
}

// Ce que mBlock place dans setup() : begin() + enregistrement des handlers.
void setup() {
  voiture.begin();
  voiture.quandBouton(0, voitureBoutonHandler0);
  voiture.quandBouton(1, voitureBoutonHandler1);
  voiture.quandBouton(2, voitureBoutonHandler2);
  voiture.quandBouton(3, voitureBoutonHandler3);
  voiture.quandBouton(4, voitureBoutonHandler4);
  voiture.quandBouton(5, voitureBoutonHandler5);
  voiture.quandBouton(6, voitureBoutonHandler6);
  voiture.quandBouton(7, voitureBoutonHandler7);
  voiture.quandRelache(voitureRelacheHandler8);
  voiture.quandPhare(voiturePhareHandler9);
}

// Ce que mBlock place dans loop() : voiture.loop().
void loop() {
  voiture.loop();
}
