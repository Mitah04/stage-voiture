// Voiture.cpp - runtime Arduino de l'extension mBlock "Voiture" v2.1.0
#include "Voiture.h"
#include <SoftwareSerial.h>

// Port serie logiciel pour le HC-06 (D10 = RX, D11 = TX). D0/D1 restent libres pour l'USB.
static SoftwareSerial bt(VOITURE_BT_RX, VOITURE_BT_TX);

// Libelles des modes, indexes par _mode (0 = S, 1 = F, ..., 8 = BR).
static const char *const MODES[] = { "S", "F", "B", "L", "R", "FL", "FR", "BL", "BR" };

Voiture::Voiture()
  : _nbBoutons(0), _nbRelache(0), _nbPhare(0), _initialise(false), _dansLoop(false),
    _enMouvement(false), _ledApp(false), _phareAllume(false), _puissanceGauche(0), _puissanceDroit(0),
    _mode(0), _derniereCommande(0), _derniereTelemetrie(0), _rxLen(0), _rxOverflow(false) {
  _rxBuf[0] = '\0';
}

void Voiture::begin() {
  if (_initialise) {
    return;  // begin() peut etre appele plusieurs fois sans risque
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

// Applique la puissance stockee d'un cote sur les broches IN et EN du L298N.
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
  // Moyenne des vitesses circonferentielles des 2 cotes :
  //   v_mm_s = (|gauche| + |droit|) / (2 * 255) * VMAX_MM_S
  //   v_cm_s = arrondi(v_mm_s / 10)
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

// Compare une ligne (deja en majuscules) a une commande, sans tenir compte des espaces.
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
  // Telemetrie immediate seulement quand l'etat change (evite un flux inutile
  // si l'application repete la meme direction en heartbeat).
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
  // Etat envoye par le bouton phare de l'application. Un changement d'etat
  // (appui sur le bouton, qui est un interrupteur a bascule) declenche le bloc
  // "quand le bouton phare est appuye". La LED physique n'est modifiee que par
  // les blocs phare que les jeunes programment (allumer / eteindre / inverser).
  if (allume != _ledApp) {
    _ledApp = allume;
    _declencherPhare();
  }
}

void Voiture::_traiterLigne(char *ligne) {
  // Supprimer les espaces en debut et fin de ligne.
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

  // Tout mettre en majuscules (minuscules acceptees).
  for (size_t i = 0; i < n; i++) {
    if (ligne[i] >= 'a' && ligne[i] <= 'z') {
      ligne[i] = (char)(ligne[i] - 'a' + 'A');
    }
  }

  // Toute ligne reconnue reinitialise le chien de garde (heartbeat).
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
    // La vitesse n'est plus pilotee par l'application : commande acceptee et ignoree.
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
  // Lignes inconnues : ignorees.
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
      _rxOverflow = true;  // ligne trop longue : ignoree jusqu'au prochain '\n'
    }
  }
}

void Voiture::loop() {
  if (!_initialise) {
    begin();
  }
  // Protege contre les appels imbriques : les blocs "attendre" de mBlock
  // rappellent _loop(), donc loop(), pendant leur execution.
  if (_dansLoop) {
    return;
  }
  _dansLoop = true;

  _lireBluetooth();

  // Chien de garde : plus aucune ligne valide depuis trop longtemps.
  if (_enMouvement && (millis() - _derniereCommande > VOITURE_TIMEOUT_MS)) {
    _enMouvement = false;
    _mode = 0;
    arreter();
    _declencherRelache();
    _envoyerTelemetrie();
  }

  // Telemetrie periodique pendant un mouvement.
  if (_enMouvement && (millis() - _derniereTelemetrie >= VOITURE_TELEMETRIE_MS)) {
    _envoyerTelemetrie();
  }

  _dansLoop = false;
}
