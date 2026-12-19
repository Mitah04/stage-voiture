// Voiture.h - extension mBlock "Voiture" v2.1.0 (voiture du stage d'hiver)
// Carte : Arduino Uno R3 + module L298N + module Bluetooth HC-06
//
// Cablage (inchange, voir documentation/Cablage_voiture_L298N.pdf) :
//   ENA = D5  (PWM, puissance cote gauche)     IN1 = D7, IN2 = D8  (sens cote gauche)
//   ENB = D6  (PWM, puissance cote droit)      IN3 = D4, IN4 = D12 (sens cote droit)
//   Phare : LED (+ resistance 220-330 ohms) entre D13 et GND (la LED integree D13 s'allume aussi)
//   HC-06 : TXD -> D10 (RX du port logiciel), RXD -> D11 (TX du port logiciel), 9600 bauds
//
// Protocole de l'application (texte, une ligne par message terminee par '\n', 9600 8N1) :
//   F  avant        B  arriere       L  gauche (pivot)     R  droite (pivot)
//   FL avant-gauche FR avant-droite  BL arriere-gauche     BR arriere-droite   S stop
//   SPD:<n> : accepte mais ignore pour la vitesse (la vitesse est fixee par les blocs
//   moteurs des jeunes).
//   LED:1 / LED:0 : etat du bouton phare de l'application ; un CHANGEMENT d'etat declenche
//   le bloc-chapeau "quand le bouton phare est appuye" (les jeunes allument/eteignent
//   eux-memes la LED avec les blocs phare : allumer, eteindre, inverser).
//   PING (ou toute ligne valide) : sert de heartbeat pour le chien de garde.
//
// Reponse de la voiture vers l'application (toutes les 500 ms en mouvement, et des
// qu'un etat change) :
//   STATE:<mode>,<vitesse_estimee_cm_s>,<led>
//   - mode : S, F, B, L, R, FL, FR, BL, BR
//   - vitesse_estimee_cm_s : vitesse estimee en cm/s (0..43), voir vitesseEstimeeCmS()
//   - led : etat physique de la LED du phare (0 ou 1), tel que code par les jeunes
//
// Securite : si aucune ligne valide n'arrive pendant VOITURE_TIMEOUT_MS, les moteurs
// s'arretent et les blocs "quand le bouton est relache" sont executes.
// L'application doit donc envoyer un heartbeat (par ex. la direction courante ou PING)
// toutes les 100 a 250 ms tant qu'une direction est active.

#ifndef VOITURE_H
#define VOITURE_H

#include <Arduino.h>

#define VOITURE_PIN_ENA 5
#define VOITURE_PIN_ENB 6
#define VOITURE_PIN_IN1 7
#define VOITURE_PIN_IN2 8
#define VOITURE_PIN_IN3 4
#define VOITURE_PIN_IN4 12
#define VOITURE_PIN_PHARE 13

#define VOITURE_BT_RX 10
#define VOITURE_BT_TX 11
#define VOITURE_BT_BAUD 9600

// Delai sans ligne valide (ms) avant l'arret de securite. Doit rester superieur
// a l'intervalle du heartbeat de l'application (100 a 250 ms conseilles).
#define VOITURE_TIMEOUT_MS 500UL

// Periode d'envoi de la telemetrie pendant un mouvement (ms).
#define VOITURE_TELEMETRIE_MS 500UL

// Estimation de vitesse : moteur TT 1:48 donne pour 125 tr/min en sortie (donnee
// constructeur Otronic), roue de 66 mm de diametre.
//   v_max = 125 tr/min / 60 * pi * 66 mm = 431,97 mm/s -> 432 mm/s (0,432 m/s)
// La vitesse est supposee proportionnelle a la puissance PWM demandee.
#define VOITURE_ROUE_DIAMETRE_MM 66
#define VOITURE_ROUE_TR_MIN_MAX 125
#define VOITURE_VMAX_MM_S 432UL

#define VOITURE_MAX_BOUTONS 16
#define VOITURE_MAX_RELACHE 4
#define VOITURE_MAX_PHARE 4
#define VOITURE_LIGNE_MAX 24

class Voiture {
public:
  Voiture();
  void begin();
  void loop();

  // Blocs moteurs : puissance signee de -255 a 255 (0 = arret, negatif = arriere)
  void moteurGauche(int puissance);
  void moteurDroit(int puissance);
  void arreter();

  // Blocs phare (LED sur D13)
  void allumerPhare();
  void eteindrePhare();
  void inverserPhare();
  bool phareAllume() const;

  // Enregistrement des handlers (blocs-chapeaux)
  //   bouton : 0=F(haut), 1=B(bas), 2=L(gauche), 3=R(droite),
  //            4=FL(haut+gauche), 5=FR(haut+droite), 6=BL(bas+gauche), 7=BR(bas+droite)
  void quandBouton(uint8_t bouton, void (*callback)());
  void quandRelache(void (*callback)());
  void quandPhare(void (*callback)());

  // Vitesse estimee (cm/s) d'apres les puissances demandees par les blocs.
  // Moyenne des vitesses circonferentielles des deux cotes (en valeur absolue).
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
  bool _ledApp;        // dernier etat du bouton phare recu de l'application
  bool _phareAllume;   // etat physique de la LED du phare (pilote par les blocs des jeunes)

  int _puissanceGauche;  // derniere puissance demandee par les blocs (-255..255)
  int _puissanceDroit;
  uint8_t _mode;         // 0=S, 1=F, 2=B, 3=L, 4=R, 5=FL, 6=FR, 7=BL, 8=BR

  unsigned long _derniereCommande;
  unsigned long _derniereTelemetrie;

  // Receptions de lignes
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

#endif
