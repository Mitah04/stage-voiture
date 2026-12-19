// Mock SoftwareSerial.h : RX depuis mockFeed(), TX capturee dans mockBtTx.
#ifndef MOCK_SOFTWARESERIAL_H
#define MOCK_SOFTWARESERIAL_H

#include "Arduino.h"

class SoftwareSerial {
public:
  SoftwareSerial(int rx, int tx) { (void)rx; (void)tx; }
  void begin(long baud) { (void)baud; }
  int available() { return (int)mockBtRx.size(); }
  int read() {
    if (mockBtRx.empty()) return -1;
    char c = mockBtRx.front();
    mockBtRx.pop_front();
    return (unsigned char)c;
  }
  void print(const char *s) { mockBtTx += s; }
  void print(char c) { mockBtTx += c; }
  void print(int v) { mockBtTx += std::to_string(v); }
  void write(char c) { mockBtTx += c; }
};

#endif
