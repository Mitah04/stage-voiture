#!/usr/bin/env bash
# Compile et execute les tests hote du runtime Voiture et du motif de code genere (sans Arduino).
set -e
cd "$(dirname "$0")/.."
echo "== Tests du runtime Voiture =="
g++ -std=c++17 -Wall -Wextra -I tests/mock -I runtime tests/test_voiture.cpp runtime/Voiture.cpp -o /tmp/test_voiture
/tmp/test_voiture
echo
echo "== Test du motif de code genere par mBlock =="
g++ -std=c++17 -Wall -Wextra -I tests/mock -I runtime tests/test_generated_sketch.cpp runtime/Voiture.cpp -o /tmp/test_generated_sketch
/tmp/test_generated_sketch
