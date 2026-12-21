// Tests hote du runtime Voiture v2.0.0 (sans Arduino ni HC-06).
// Compile avec les mocks : voir tests/run_tests.sh
#include "Arduino.h"
#include "SoftwareSerial.h"
#include "Voiture.h"

#include <cstdio>
#include <cstdlib>
#include <string>

static Voiture voiture;

static int appels[8];
static int totalAppels = 0;
static int appelsRelache = 0;
static int appelsRelache2 = 0;
static int appelsPhare = 0;
static bool imbriqueTeste = false;

// Comportements typiques que les jeunes programment avec les blocs moteurs.
static void hHaut()      { totalAppels++; appels[0]++; voiture.moteurGauche(150);  voiture.moteurDroit(150); }
static void hBas()       { totalAppels++; appels[1]++; voiture.moteurGauche(-150); voiture.moteurDroit(-150); }
static void hGauche()    { totalAppels++; appels[2]++; voiture.moteurGauche(-150); voiture.moteurDroit(150); }
static void hDroite()    { totalAppels++; appels[3]++; voiture.moteurGauche(150);  voiture.moteurDroit(-150); }
static void hHautG()     { totalAppels++; appels[4]++; voiture.moteurGauche(100);  voiture.moteurDroit(150); }
static void hHautD()     { totalAppels++; appels[5]++; voiture.moteurGauche(150);  voiture.moteurDroit(100); }
static void hBasG()      { totalAppels++; appels[6]++; voiture.moteurGauche(-80);  voiture.moteurDroit(-200); }
static void hBasD()      { totalAppels++; appels[7]++; voiture.moteurGauche(-200); voiture.moteurDroit(-80); }
static void hRelache()   { appelsRelache++; voiture.arreter(); }
static void hRelache2()  { appelsRelache2++; }
static void hPhare()     { appelsPhare++; voiture.inverserPhare(); }
static void hImbrique()  {
  totalAppels++;
  voiture.moteurGauche(100);
  voiture.loop();  // simule un bloc "attendre" de mBlock : doit revenir immediatement
  imbriqueTeste = true;
}

static int echecs = 0;
#define VERIFIER(cond, msg) do { \
  if (!(cond)) { std::printf("ECHEC: %s (ligne %d)\n", msg, __LINE__); echecs++; } \
  else { std::printf("ok    : %s\n", msg); } \
} while (0)

static int nbLignes(const std::string &s) {
  int n = 0;
  for (char c : s) if (c == '\n') n++;
  return n;
}
static bool txSeTerminePar(const std::string &suffixe) {
  return mockBtTx.size() >= suffixe.size() &&
         mockBtTx.compare(mockBtTx.size() - suffixe.size(), suffixe.size(), suffixe) == 0;
}

int main() {
  mockReset();
  voiture.begin();

  // 1) Etat initial
  VERIFIER(mockPinMode[VOITURE_PIN_ENA] == OUTPUT && mockPinMode[VOITURE_PIN_ENB] == OUTPUT, "ENA/ENB en sortie");
  VERIFIER(mockPinMode[VOITURE_PIN_IN1] == OUTPUT && mockPinMode[VOITURE_PIN_IN2] == OUTPUT && mockPinMode[VOITURE_PIN_IN3] == OUTPUT && mockPinMode[VOITURE_PIN_IN4] == OUTPUT, "IN1-IN4 en sortie");
  VERIFIER(mockPinMode[VOITURE_PIN_PHARE] == OUTPUT && mockDigital[VOITURE_PIN_PHARE] == LOW, "phare D13 en sortie, eteint au demarrage");
  VERIFIER(mockAnalog[VOITURE_PIN_ENA] == 0 && mockAnalog[VOITURE_PIN_ENB] == 0, "moteurs arretes au demarrage");
  VERIFIER(voiture.vitesseEstimeeCmS() == 0, "vitesse estimee nulle au demarrage");
  VERIFIER(mockBtTx.empty(), "aucune telemetrie tant que rien ne bouge");

  // 2) Enregistrement des handlers (8 directions + relache)
  voiture.quandBouton(0, hHaut);
  voiture.quandBouton(1, hBas);
  voiture.quandBouton(2, hGauche);
  voiture.quandBouton(3, hDroite);
  voiture.quandBouton(4, hHautG);
  voiture.quandBouton(5, hHautD);
  voiture.quandBouton(6, hBasG);
  voiture.quandBouton(7, hBasD);
  voiture.quandRelache(hRelache);
  voiture.quandRelache(hRelache2);
  voiture.quandPhare(hPhare);

  // 3) F : avant, telemetrie immediate (vitesse estimee 25 cm/s = 0,25 m/s)
  mockFeed("F\n");
  voiture.loop();
  VERIFIER(appels[0] == 1, "F declenche le handler haut");
  VERIFIER(mockDigital[VOITURE_PIN_IN1] == HIGH && mockDigital[VOITURE_PIN_IN2] == LOW && mockAnalog[VOITURE_PIN_ENA] == 150, "F : cote gauche en avant a 150");
  VERIFIER(mockDigital[VOITURE_PIN_IN3] == HIGH && mockDigital[VOITURE_PIN_IN4] == LOW && mockAnalog[VOITURE_PIN_ENB] == 150, "F : cote droit en avant a 150");
  VERIFIER(voiture.vitesseEstimeeCmS() == 25, "F : vitesse estimee = 25 cm/s");
  VERIFIER(mockBtTx == "STATE:F,25,0\n", "F : telemetrie STATE:F,25,0");

  // 4) Heartbeat F a t+300 ms : handler rappele, pas de telemetrie immediate
  mockAdvance(300);
  mockFeed("F\n");
  voiture.loop();
  VERIFIER(appels[0] == 2, "F repete (heartbeat) : handler rappele");
  VERIFIER(nbLignes(mockBtTx) == 1 && appelsRelache == 0, "F repete : pas de nouvelle telemetrie immediate, pas de relache");

  // 5) Telemetrie periodique a t = 500 ms depuis le dernier envoi
  mockAdvance(200);  // t = 500 ms
  voiture.loop();
  VERIFIER(nbLignes(mockBtTx) == 2 && txSeTerminePar("STATE:F,25,0\n"), "telemetrie periodique toutes les 500 ms en mouvement");
  VERIFIER(mockAnalog[VOITURE_PIN_ENA] == 150 && mockAnalog[VOITURE_PIN_ENB] == 150, "toujours en mouvement apres heartbeat");

  // 6) Chien de garde : plus rien depuis 501 ms (derniere commande a t=300, on est a t=801)
  mockAdvance(301);
  voiture.loop();
  VERIFIER(mockAnalog[VOITURE_PIN_ENA] == 0 && mockAnalog[VOITURE_PIN_ENB] == 0, "timeout : moteurs arretes");
  VERIFIER(mockDigital[VOITURE_PIN_IN1] == LOW && mockDigital[VOITURE_PIN_IN2] == LOW && mockDigital[VOITURE_PIN_IN3] == LOW && mockDigital[VOITURE_PIN_IN4] == LOW, "timeout : broches de sens a LOW");
  VERIFIER(appelsRelache == 1 && appelsRelache2 == 1, "timeout : handlers relache appeles");
  VERIFIER(txSeTerminePar("STATE:S,0,0\n"), "timeout : telemetrie STATE:S,0,0");
  int lignesApresStop = nbLignes(mockBtTx);
  mockAdvance(1500);
  voiture.loop();
  VERIFIER(nbLignes(mockBtTx) == lignesApresStop, "au repos : pas de telemetrie periodique");
  mockFeed("S\n");
  voiture.loop();
  VERIFIER(appelsRelache == 1 && nbLignes(mockBtTx) == lignesApresStop, "S recu deja arrete : ni relache ni telemetrie en double");

  // 7) Ligne SPD ignoree (et non traitee comme un S) + heartbeat PING
  mockFeed("l\n");  // minuscule acceptee -> gauche (pivot), code protocole L
  voiture.loop();
  VERIFIER(appels[2] == 1, "l minuscule declenche le handler gauche");
  VERIFIER(mockDigital[VOITURE_PIN_IN1] == LOW && mockDigital[VOITURE_PIN_IN2] == HIGH && mockAnalog[VOITURE_PIN_ENA] == 150, "L : cote gauche en arriere a 150");
  VERIFIER(mockDigital[VOITURE_PIN_IN3] == HIGH && mockDigital[VOITURE_PIN_IN4] == LOW && mockAnalog[VOITURE_PIN_ENB] == 150, "L : cote droit en avant a 150");
  VERIFIER(txSeTerminePar("STATE:L,25,0\n"), "L : telemetrie STATE:L,25,0");
  int l1 = nbLignes(mockBtTx);
  mockAdvance(400);
  mockFeed("SPD:128\n");  // doit etre ignore, mais compter comme ligne valide (heartbeat)
  voiture.loop();
  VERIFIER(appels[2] == 1 && appelsRelache == 1 && mockAnalog[VOITURE_PIN_ENA] == 150 && mockAnalog[VOITURE_PIN_ENB] == 150,
          "SPD:128 ignore : pas de stop, pas de relache, moteurs inchanges");
  VERIFIER(nbLignes(mockBtTx) == l1, "SPD:128 ignore : pas de telemetrie immediate");
  mockAdvance(300);  // t = 700 depuis derniere telemetrie -> envoi periodique
  voiture.loop();
  VERIFIER(nbLignes(mockBtTx) == l1 + 1 && txSeTerminePar("STATE:L,25,0\n"), "SPD:128 a maintenu le chien de garde + telemetrie periodique");
  // PING maintient la voiture en mouvement
  mockAdvance(300);  // 600 ms depuis SPD -> on envoie PING avant le loop pour eviter le timeout
  mockFeed("PING\n");
  voiture.loop();
  VERIFIER(mockAnalog[VOITURE_PIN_ENA] == 150 && appelsRelache == 1, "PING : la voiture continue d'avancer");
  mockAdvance(400);
  voiture.loop();
  VERIFIER(mockAnalog[VOITURE_PIN_ENA] == 150 && appelsRelache == 1, "400 ms apres PING : toujours en mouvement");
  mockAdvance(101);
  voiture.loop();
  VERIFIER(mockAnalog[VOITURE_PIN_ENA] == 0 && appelsRelache == 2, "501 ms apres PING : arret de securite");

  // 8) Phare + diagonales : FL, FR, BL, BR (vitesses estimees)
  mockFeed("LED:1\n");  // bouton phare de l'app -> chapeau phare -> inverserPhare -> LED D13 allumee
  voiture.loop();
  VERIFIER(appelsPhare == 1 && mockDigital[VOITURE_PIN_PHARE] == HIGH && voiture.phareAllume(), "LED:1 : chapeau phare declenche, LED D13 allumee");
  VERIFIER(txSeTerminePar("STATE:S,0,1\n"), "LED:1 : telemetrie STATE:S,0,1");
  mockFeed("LED:1\n");  // meme etat : pas un nouvel appui
  voiture.loop();
  VERIFIER(appelsPhare == 1 && mockDigital[VOITURE_PIN_PHARE] == HIGH, "LED:1 repete : pas de nouvel appui, LED inchangee");
  mockFeed("FL\n");
  voiture.loop();
  VERIFIER(appels[4] == 1, "FL declenche le handler haut+gauche");
  VERIFIER(mockAnalog[VOITURE_PIN_ENA] == 100 && mockAnalog[VOITURE_PIN_ENB] == 150 && mockDigital[VOITURE_PIN_IN1] == HIGH && mockDigital[VOITURE_PIN_IN2] == LOW && mockDigital[VOITURE_PIN_IN3] == HIGH && mockDigital[VOITURE_PIN_IN4] == LOW,
          "FL : gauche 100, droit 150, les 2 en avant");
  VERIFIER(txSeTerminePar("STATE:FL,21,1\n"), "FL : telemetrie STATE:FL,21,1");
  mockFeed("FR\n");
  voiture.loop();
  VERIFIER(appels[5] == 1 && mockAnalog[VOITURE_PIN_ENA] == 150 && mockAnalog[VOITURE_PIN_ENB] == 100, "FR : gauche 150, droit 100");
  VERIFIER(txSeTerminePar("STATE:FR,21,1\n"), "FR : telemetrie STATE:FR,21,1");
  mockFeed("BL\n");
  voiture.loop();
  VERIFIER(appels[6] == 1 && mockAnalog[VOITURE_PIN_ENA] == 80 && mockAnalog[VOITURE_PIN_ENB] == 200, "BL : gauche 80, droit 200 en arriere");
  VERIFIER(mockDigital[VOITURE_PIN_IN1] == LOW && mockDigital[VOITURE_PIN_IN2] == HIGH && mockDigital[VOITURE_PIN_IN3] == LOW && mockDigital[VOITURE_PIN_IN4] == HIGH, "BL : les 2 cotes en arriere");
  VERIFIER(txSeTerminePar("STATE:BL,24,1\n"), "BL : telemetrie STATE:BL,24,1");
  mockFeed("BR\n");
  voiture.loop();
  VERIFIER(appels[7] == 1 && mockAnalog[VOITURE_PIN_ENA] == 200 && mockAnalog[VOITURE_PIN_ENB] == 80, "BR : gauche 200, droit 80 en arriere");
  VERIFIER(txSeTerminePar("STATE:BR,24,1\n"), "BR : telemetrie STATE:BR,24,1");
  mockFeed("S\n");
  voiture.loop();
  VERIFIER(appelsRelache == 3 && mockAnalog[VOITURE_PIN_ENA] == 0 && mockAnalog[VOITURE_PIN_ENB] == 0, "S : arret + handler relache");
  VERIFIER(txSeTerminePar("STATE:S,0,1\n"), "S : telemetrie STATE:S,0,1 (phare toujours allume)");
  mockFeed("LED:0\n");
  voiture.loop();
  VERIFIER(appelsPhare == 2 && mockDigital[VOITURE_PIN_PHARE] == LOW, "LED:0 : chapeau phare declenche, LED D13 eteinte");
  VERIFIER(txSeTerminePar("STATE:S,0,0\n"), "LED:0 : telemetrie STATE:S,0,0");
  mockFeed("LED:0\n");
  voiture.loop();
  VERIFIER(appelsPhare == 2 && mockDigital[VOITURE_PIN_PHARE] == LOW, "LED:0 repete : pas de nouvel appui");

  // 9) B, R et CRLF
  mockFeed("B\r\n");
  voiture.loop();
  VERIFIER(appels[1] == 1 && mockAnalog[VOITURE_PIN_ENA] == 150 && mockAnalog[VOITURE_PIN_ENB] == 150 && mockDigital[VOITURE_PIN_IN1] == LOW && mockDigital[VOITURE_PIN_IN2] == HIGH && mockDigital[VOITURE_PIN_IN3] == LOW && mockDigital[VOITURE_PIN_IN4] == HIGH,
          "B avec CRLF : les 2 cotes en arriere");
  VERIFIER(txSeTerminePar("STATE:B,25,0\n"), "B : telemetrie STATE:B,25,0");
  mockFeed("R\n");
  voiture.loop();
  VERIFIER(appels[3] == 1 && mockAnalog[VOITURE_PIN_ENA] == 150 && mockAnalog[VOITURE_PIN_ENB] == 150 && mockDigital[VOITURE_PIN_IN1] == HIGH && mockDigital[VOITURE_PIN_IN2] == LOW && mockDigital[VOITURE_PIN_IN3] == LOW && mockDigital[VOITURE_PIN_IN4] == HIGH,
          "R : gauche avant, droit arriere");
  VERIFIER(txSeTerminePar("STATE:R,25,0\n"), "R : telemetrie STATE:R,25,0");
  mockFeed("S\n");
  voiture.loop();

  // 10) Limites de puissance et vitesse estimee max
  voiture.moteurGauche(300);
  voiture.moteurDroit(-400);
  VERIFIER(mockAnalog[VOITURE_PIN_ENA] == 255 && mockDigital[VOITURE_PIN_IN1] == HIGH && mockDigital[VOITURE_PIN_IN2] == LOW, "puissance > 255 limitee a 255");
  VERIFIER(mockAnalog[VOITURE_PIN_ENB] == 255 && mockDigital[VOITURE_PIN_IN3] == LOW && mockDigital[VOITURE_PIN_IN4] == HIGH, "puissance < -255 limitee a -255 (arriere)");
  VERIFIER(voiture.vitesseEstimeeCmS() == 43, "vitesse estimee max = 43 cm/s (0,43 m/s)");
  voiture.moteurGauche(0);
  VERIFIER(mockAnalog[VOITURE_PIN_ENA] == 0 && voiture.vitesseEstimeeCmS() == 22, "puissance gauche 0 : vitesse estimee = 22 cm/s (cote droit seul a 255)");
  voiture.arreter();
  VERIFIER(mockAnalog[VOITURE_PIN_ENA] == 0 && mockAnalog[VOITURE_PIN_ENB] == 0 && voiture.vitesseEstimeeCmS() == 0, "arreter() : moteurs et vitesse estimee a 0");

  // 10 bis) Blocs phare : allumer, eteindre, inverser
  voiture.allumerPhare();
  VERIFIER(mockDigital[VOITURE_PIN_PHARE] == HIGH && voiture.phareAllume(), "allumer le phare : D13 HIGH");
  VERIFIER(txSeTerminePar("STATE:S,0,1\n"), "allumer le phare : telemetrie STATE:S,0,1");
  voiture.eteindrePhare();
  VERIFIER(mockDigital[VOITURE_PIN_PHARE] == LOW && !voiture.phareAllume(), "eteindre le phare : D13 LOW");
  VERIFIER(txSeTerminePar("STATE:S,0,0\n"), "eteindre le phare : telemetrie STATE:S,0,0");
  voiture.inverserPhare();
  VERIFIER(mockDigital[VOITURE_PIN_PHARE] == HIGH && voiture.phareAllume(), "inverser le phare : allume");
  VERIFIER(txSeTerminePar("STATE:S,0,1\n"), "inverser le phare : telemetrie STATE:S,0,1");
  voiture.inverserPhare();
  VERIFIER(mockDigital[VOITURE_PIN_PHARE] == LOW && !voiture.phareAllume(), "inverser le phare : eteint");
  VERIFIER(txSeTerminePar("STATE:S,0,0\n"), "inverser le phare : telemetrie STATE:S,0,0");

  // 11) Plusieurs lignes d'un coup, lignes inconnues, ligne trop longue
  int avant = totalAppels;
  mockFeed("HELLO\nXXXXXXXXXXXXYYYYYYYYYYYYZZZZZZZZ\nF\n");
  voiture.loop();
  VERIFIER(totalAppels == avant + 1 && appels[0] == 3, "lignes inconnues et trop longues ignorees, F traite");
  VERIFIER(txSeTerminePar("STATE:F,25,0\n"), "F apres lignes ignorees : telemetrie correcte");
  mockFeed("S\n");
  voiture.loop();
  VERIFIER(appelsRelache == 5, "S : relache declenche");
  // S repete sans mouvement : pas de nouveau relache
  mockFeed("S\n");
  voiture.loop();
  VERIFIER(appelsRelache == 5, "S repete : pas de nouveau relache");

  // 12) Protection contre l'appel imbrique (bloc "attendre")
  // On enregistre un handler supplementaire sur le bouton FL (en plus de hHautG).
  int avantImbrique = totalAppels;
  voiture.quandBouton(4, hImbrique);
  mockFeed("FL\n");
  voiture.loop();
  VERIFIER(imbriqueTeste && mockAnalog[VOITURE_PIN_ENA] == 100 && mockAnalog[VOITURE_PIN_ENB] == 150, "appel imbrique de loop() sans blocage ni recursion");
  VERIFIER(totalAppels == avantImbrique + 2, "les 2 handlers enregistres pour FL sont appeles");
  mockFeed("S\n");
  voiture.loop();

  // 13) begin() idempotent
  voiture.moteurGauche(120);
  voiture.begin();
  VERIFIER(mockPinMode[VOITURE_PIN_ENA] == OUTPUT && mockAnalog[VOITURE_PIN_ENA] == 120, "begin() rappele : idempotent, etat des moteurs inchange");
  voiture.arreter();

  // 14) Sans bloc phare code par les jeunes : la LED physique ne s'allume pas
  Voiture voitureSansPhare;
  voitureSansPhare.begin();
  int lignesAvant = nbLignes(mockBtTx);
  mockFeed("LED:1\n");
  voitureSansPhare.loop();
  VERIFIER(mockDigital[VOITURE_PIN_PHARE] == LOW && !voitureSansPhare.phareAllume(), "sans chapeau phare : LED D13 reste eteinte");
  VERIFIER(nbLignes(mockBtTx) == lignesAvant, "sans chapeau phare : pas de telemetrie declenchee");

  std::printf("\n%s (%d echec(s))\n", echecs == 0 ? "TOUS LES TESTS PASSENT" : "DES TESTS ONT ECHOUE", echecs);
  return echecs == 0 ? 0 : 1;
}
