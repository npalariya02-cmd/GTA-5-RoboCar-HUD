package com.example.viewmodel

const val ROBOCAR_ARDUINO_SKETCH = """/*
 * GTA 5 RoboCar HUD - Arduino Uno 4WD Firmware
 * L298N: ENA=5, IN1=2, IN2=3, IN3=4, IN4=7, ENB=6
 * HC-SR04: TRIG=8, ECHO=9 | SG90 Servo: 10 | 115200 baud
 */
#include <Servo.h>

const int ENA = 5, IN1 = 2, IN2 = 3, IN3 = 4, IN4 = 7, ENB = 6;
const int TRIG_PIN = 8, ECHO_PIN = 9, SERVO_PIN = 10;

Servo camServo;
int motorSpeed = 190, camAngle = 90;
bool autoAvoidMode = false;
char currentDrive = 'S';
String inputBuffer = "";
unsigned long lastTelemetryMs = 0, avoidPhaseStartMs = 0;
int avoidPhase = 0;

void setup() {
  Serial.begin(115200);
  pinMode(ENA, OUTPUT); pinMode(IN1, OUTPUT); pinMode(IN2, OUTPUT);
  pinMode(IN3, OUTPUT); pinMode(IN4, OUTPUT); pinMode(ENB, OUTPUT);
  pinMode(TRIG_PIN, OUTPUT); pinMode(ECHO_PIN, INPUT);
  camServo.attach(SERVO_PIN);
  camServo.write(camAngle);
  stopMotors();
}

void loop() {
  while (Serial.available() > 0) {
    char c = (char)Serial.read();
    if (c == '\r') continue;
    if (c == '\n') {
      inputBuffer.trim();
      if (inputBuffer.length() > 0) processCommand(inputBuffer);
      inputBuffer = "";
    } else if (inputBuffer.length() < 48) inputBuffer += c;
  }

  unsigned long now = millis();
  if (now - lastTelemetryMs >= 100) {
    lastTelemetryMs = now;
    int dist = measureDistanceCm();
    Serial.print("DIST:"); Serial.println(dist);
    if (autoAvoidMode) runAutoAvoid(dist, now);
  }
}

void processCommand(const String& cmd) {
  if (cmd == "O") { autoAvoidMode = true; avoidPhase = 0; return; }
  if (cmd == "M") { autoAvoidMode = false; avoidPhase = 0; stopMotors(); return; }
  if (cmd.startsWith("SPD:")) {
    motorSpeed = constrain(cmd.substring(4).toInt(), 70, 255);
    applyDriveState(currentDrive);
    return;
  }
  if (cmd.startsWith("CAM:")) {
    camAngle = constrain(cmd.substring(4).toInt(), 20, 160);
    camServo.write(camAngle);
    return;
  }
  if (cmd == "F" || cmd == "B" || cmd == "L" || cmd == "R" || cmd == "S") {
    if (autoAvoidMode && cmd != "S") { autoAvoidMode = false; avoidPhase = 0; }
    currentDrive = cmd.charAt(0);
    applyDriveState(currentDrive);
  }
}

void runAutoAvoid(int distCm, unsigned long now) {
  if (avoidPhase == 0) {
    if (distCm > 0 && distCm < 28) {
      stopMotors(); avoidPhase = 1; avoidPhaseStartMs = now; moveBackward();
    } else moveForward();
  } else if (avoidPhase == 1 && now - avoidPhaseStartMs >= 380) {
    avoidPhase = 2; avoidPhaseStartMs = now; turnRight();
  } else if (avoidPhase == 2 && now - avoidPhaseStartMs >= 460) {
    avoidPhase = 0; moveForward();
  }
}

void applyDriveState(char dir) {
  switch (dir) {
    case 'F': moveForward(); break;
    case 'B': moveBackward(); break;
    case 'L': turnLeft(); break;
    case 'R': turnRight(); break;
    default: stopMotors(); break;
  }
}

void moveForward()  { digitalWrite(IN1, HIGH); digitalWrite(IN2, LOW);  digitalWrite(IN3, HIGH); digitalWrite(IN4, LOW);  analogWrite(ENA, motorSpeed); analogWrite(ENB, motorSpeed); }
void moveBackward() { digitalWrite(IN1, LOW);  digitalWrite(IN2, HIGH); digitalWrite(IN3, LOW);  digitalWrite(IN4, HIGH); analogWrite(ENA, motorSpeed); analogWrite(ENB, motorSpeed); }
void turnLeft()     { digitalWrite(IN1, LOW);  digitalWrite(IN2, HIGH); digitalWrite(IN3, HIGH); digitalWrite(IN4, LOW);  analogWrite(ENA, motorSpeed); analogWrite(ENB, motorSpeed); }
void turnRight()    { digitalWrite(IN1, HIGH); digitalWrite(IN2, LOW);  digitalWrite(IN3, LOW);  digitalWrite(IN4, HIGH); analogWrite(ENA, motorSpeed); analogWrite(ENB, motorSpeed); }
void stopMotors()   { digitalWrite(IN1, LOW);  digitalWrite(IN2, LOW);  digitalWrite(IN3, LOW);  digitalWrite(IN4, LOW);  analogWrite(ENA, 0); analogWrite(ENB, 0); }

int measureDistanceCm() {
  digitalWrite(TRIG_PIN, LOW); delayMicroseconds(2);
  digitalWrite(TRIG_PIN, HIGH); delayMicroseconds(10);
  digitalWrite(TRIG_PIN, LOW);
  unsigned long d = pulseIn(ECHO_PIN, HIGH, 24000UL);
  return d == 0 ? 250 : constrain((int)(d * 0.0343 / 2.0), 2, 400);
}"""
