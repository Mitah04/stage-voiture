// Mock Arduino.h pour tester le runtime Voiture sur PC (hors materiel).
#ifndef MOCK_ARDUINO_H
#define MOCK_ARDUINO_H

#include <cstdint>
#include <deque>
#include <string>

#define HIGH 1
#define LOW 0
#define OUTPUT 1
#define INPUT 0

inline int mockPinMode[32];
inline int mockDigital[32];
inline int mockAnalog[32];
inline unsigned long mockNow = 0;
inline std::deque<char> mockBtRx;
inline std::string mockBtTx;

inline void pinMode(uint8_t pin, int mode) { mockPinMode[pin] = mode; }
inline void digitalWrite(uint8_t pin, int value) { mockDigital[pin] = value; }
inline void analogWrite(uint8_t pin, int value) { mockAnalog[pin] = value; }
inline unsigned long millis() { return mockNow; }
inline void mockAdvance(unsigned long ms) { mockNow += ms; }
inline void mockFeed(const std::string &s) {
  for (char c : s) mockBtRx.push_back(c);
}
inline void mockReset() {
  for (int i = 0; i < 32; i++) { mockPinMode[i] = 0; mockDigital[i] = 0; mockAnalog[i] = 0; }
  mockBtRx.clear();
  mockBtTx.clear();
  mockNow = 0;
}

#endif
