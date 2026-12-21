// Verification du motif de code Arduino C genere par mBlock a partir des blocs
// de l'extension v2.0.0 (meme principe que l'extension officielle Upload Mode
// Broadcast : fonctions handler declarees avec $INDEX, corps avec $BRANCH,
// enregistrement dans setup(), voiture.loop() dans _loop()).
// Le code ci-dessous est equivalent a ce que produirait mBlock pour :
//   quand le bouton haut est appuye -> moteur gauche 150 / moteur droit 150
//   quand les boutons haut + gauche sont appuyes -> moteur gauche 100 / moteur droit 150
//   quand le bouton est relache   -> arreter les moteurs
//   quand le bouton phare est appuye -> inverser le phare
// Compile avec les mocks (tests/run_tests.sh) et simule des lignes Bluetooth.
#include "Arduino.h"
#include "Voiture.h"

#include <cstdio>
#include <string>

// --- debut du code "genere" (declare)
Voiture voiture;

void voitureBoutonHandler0() {
  voiture.moteurGauche(150);
  voiture.moteurDroit(150);
}

void voitureBoutonHandler1() {
  voiture.moteurGauche(100);
  voiture.moteurDroit(150);
}

void voitureRelacheHandler2() {
  voiture.arreter();
}

void voiturePhareHandler3() {
  voiture.inverserPhare();
}

// --- setup / code / _loop
void setup() {
  voiture.begin();
  voiture.quandBouton(0, voitureBoutonHandler0);
  voiture.quandBouton(4, voitureBoutonHandler1);
  voiture.quandRelache(voitureRelacheHandler2);
  voiture.quandPhare(voiturePhareHandler3);
}

void _loop() {
  voiture.loop();
}

static bool finitPar(const std::string &suffixe) {
  return mockBtTx.size() >= suffixe.size() &&
         mockBtTx.compare(mockBtTx.size() - suffixe.size(), suffixe.size(), suffixe) == 0;
}

int main() {
  setup();
  int echecs = 0;

  mockFeed("F\n");
  _loop();
  if (!(mockAnalog[VOITURE_PIN_ENA] == 150 && mockAnalog[VOITURE_PIN_ENB] == 150 && mockDigital[VOITURE_PIN_IN1] == HIGH && mockDigital[VOITURE_PIN_IN2] == LOW &&
        finitPar("STATE:F,25,0\n"))) {
    std::printf("ECHEC: motif genere — haut + telemetrie\n");
    echecs++;
  } else {
    std::printf("ok    : code genere — bouton haut => moteurs avant 150 + STATE:F,25,0\n");
  }

  mockAdvance(200);
  mockFeed("FL\n");
  _loop();
  if (!(mockAnalog[VOITURE_PIN_ENA] == 100 && mockAnalog[VOITURE_PIN_ENB] == 150 && mockDigital[VOITURE_PIN_IN1] == HIGH && mockDigital[VOITURE_PIN_IN2] == LOW &&
        mockDigital[VOITURE_PIN_IN3] == HIGH && mockDigital[VOITURE_PIN_IN4] == LOW && finitPar("STATE:FL,21,0\n"))) {
    std::printf("ECHEC: motif genere — haut + gauche + telemetrie\n");
    echecs++;
  } else {
    std::printf("ok    : code genere — boutons haut + gauche => 100/150 + STATE:FL,21,0\n");
  }

  mockAdvance(200);
  mockFeed("S\n");
  _loop();
  if (!(mockAnalog[VOITURE_PIN_ENA] == 0 && mockAnalog[VOITURE_PIN_ENB] == 0 && finitPar("STATE:S,0,0\n"))) {
    std::printf("ECHEC: motif genere — relache\n");
    echecs++;
  } else {
    std::printf("ok    : code genere — relache => moteurs arretes + STATE:S,0,0\n");
  }

  mockFeed("LED:1\n");
  _loop();
  if (!(mockDigital[VOITURE_PIN_PHARE] == HIGH && voiture.phareAllume() && finitPar("STATE:S,0,1\n"))) {
    std::printf("ECHEC: motif genere — phare\n");
    echecs++;
  } else {
    std::printf("ok    : code genere — bouton phare => LED D13 allumee + STATE:S,0,1\n");
  }

  std::printf("%s\n", echecs == 0 ? "MOTIF GENERE : OK" : "MOTIF GENERE : ECHEC");
  return echecs ? 1 : 0;
}
