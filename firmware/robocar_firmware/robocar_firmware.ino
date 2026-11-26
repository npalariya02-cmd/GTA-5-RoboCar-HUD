/*
 * GTA 5 RoboCar HUD - Arduino Uno 4WD Firmware
 * Hardware:
 *   - L298N Motor Driver: ENA=5, IN1=2, IN2=3, IN3=4, IN4=7, ENB=6
 *   - HC-SR04 Ultrasonic (Front): TRIG=8, ECHO=9
 *   - SG90 Camera Pan Servo: SERVO_PIN=10 (20° Right to 160° Left, 90° Center)
 *   - Serial Baud Rate: 115200
 *
 * Supported Commands (newline-terminated):
 *   F | B | L | R | S       -> Drive Forward, Backward, Left, Right, Stop
 *   O | M                   -> Auto-Avoid Mode ON | Manual Mode
 *   SPD:<70..255>           -> Set motor PWM speed
 *   CAM:<20..160>           -> Pan SG90 camera servo angle
 *
 * Emitted Telemetry:
 *   DIST:<cm>               -> Front ultrasonic obstacle distance (every ~100ms)
 */

#include <Servo.h>

// L298N Motor Pins
const int ENA = 5;
const int IN1 = 2;
const int IN2 = 3;
const int IN3 = 4;
const int IN4 = 7;
const int ENB = 6;

// HC-SR04 Ultrasonic Pins
const int TRIG_PIN = 8;
const int ECHO_PIN = 9;

// SG90 Camera Pan Servo
const int SERVO_PIN = 10;
Servo camServo;

// State
int motorSpeed = 190;
int camAngle = 90;
bool autoAvoidMode = false;
char currentDrive = 'S';

String inputBuffer = "";
unsigned long lastTelemetryMs = 0;
unsigned long avoidPhaseStartMs = 0;
int avoidPhase = 0; // 0: cruise, 1: reverse, 2: turn
int lastDistanceCm = 200;

void setup() {
  Serial.begin(115200);

  pinMode(ENA, OUTPUT);
  pinMode(IN1, OUTPUT);
  pinMode(IN2, OUTPUT);
  pinMode(IN3, OUTPUT);
  pinMode(IN4, OUTPUT);
  pinMode(ENB, OUTPUT);

  pinMode(TRIG_PIN, OUTPUT);
  pinMode(ECHO_PIN, INPUT);

  camServo.attach(SERVO_PIN);
  camServo.write(camAngle);

  stopMotors();
  Serial.println("READY:ROBOCAR_UNO_115200");
}

void loop() {
  readSerialCommands();

  unsigned long now = millis();
  if (now - lastTelemetryMs >= 100) {
    lastTelemetryMs = now;
    lastDistanceCm = measureDistanceCm();
    Serial.print("DIST:");
    Serial.println(lastDistanceCm);

    if (autoAvoidMode) {
      runAutoAvoid(lastDistanceCm, now);
    }
  }
}

void readSerialCommands() {
  while (Serial.available() > 0) {
    char c = (char)Serial.read();
    if (c == '\r') continue;
    if (c == '\n') {
      inputBuffer.trim();
      if (inputBuffer.length() > 0) {
        processCommand(inputBuffer);
      }
      inputBuffer = "";
    } else {
      if (inputBuffer.length() < 48) {
        inputBuffer += c;
      }
    }
  }
}

void processCommand(const String& cmd) {
  if (cmd == "O") {
    autoAvoidMode = true;
    avoidPhase = 0;
    return;
  }
  if (cmd == "M") {
    autoAvoidMode = false;
    avoidPhase = 0;
    stopMotors();
    return;
  }

  if (cmd.startsWith("SPD:")) {
    int val = cmd.substring(4).toInt();
    motorSpeed = constrain(val, 70, 255);
    applyDriveState(currentDrive);
    return;
  }

  if (cmd.startsWith("CAM:")) {
    int angle = cmd.substring(4).toInt();
    camAngle = constrain(angle, 20, 160);
    camServo.write(camAngle);
    return;
  }

  // Manual drive overrides only when not in auto-avoid, or switches back to manual on explicit drive
  if (cmd == "F" || cmd == "B" || cmd == "L" || cmd == "R" || cmd == "S") {
    if (autoAvoidMode && cmd != "S") {
      autoAvoidMode = false;
      avoidPhase = 0;
    }
    currentDrive = cmd.charAt(0);
    applyDriveState(currentDrive);
  }
}

void runAutoAvoid(int distCm, unsigned long now) {
  if (avoidPhase == 0) {
    if (distCm > 0 && distCm < 28) {
      stopMotors();
      avoidPhase = 1;
      avoidPhaseStartMs = now;
      moveBackward();
    } else {
      moveForward();
    }
  } else if (avoidPhase == 1) {
    if (now - avoidPhaseStartMs >= 380) {
      avoidPhase = 2;
      avoidPhaseStartMs = now;
      turnRight();
    }
  } else if (avoidPhase == 2) {
    if (now - avoidPhaseStartMs >= 460) {
      avoidPhase = 0;
      moveForward();
    }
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

void moveForward() {
  digitalWrite(IN1, HIGH);
  digitalWrite(IN2, LOW);
  digitalWrite(IN3, HIGH);
  digitalWrite(IN4, LOW);
  analogWrite(ENA, motorSpeed);
  analogWrite(ENB, motorSpeed);
}

void moveBackward() {
  digitalWrite(IN1, LOW);
  digitalWrite(IN2, HIGH);
  digitalWrite(IN3, LOW);
  digitalWrite(IN4, HIGH);
  analogWrite(ENA, motorSpeed);
  analogWrite(ENB, motorSpeed);
}

void turnLeft() {
  digitalWrite(IN1, LOW);
  digitalWrite(IN2, HIGH);
  digitalWrite(IN3, HIGH);
  digitalWrite(IN4, LOW);
  analogWrite(ENA, motorSpeed);
  analogWrite(ENB, motorSpeed);
}

void turnRight() {
  digitalWrite(IN1, HIGH);
  digitalWrite(IN2, LOW);
  digitalWrite(IN3, LOW);
  digitalWrite(IN4, HIGH);
  analogWrite(ENA, motorSpeed);
  analogWrite(ENB, motorSpeed);
}

void stopMotors() {
  digitalWrite(IN1, LOW);
  digitalWrite(IN2, LOW);
  digitalWrite(IN3, LOW);
  digitalWrite(IN4, LOW);
  analogWrite(ENA, 0);
  analogWrite(ENB, 0);
}

int measureDistanceCm() {
  digitalWrite(TRIG_PIN, LOW);
  delayMicroseconds(2);
  digitalWrite(TRIG_PIN, HIGH);
  delayMicroseconds(10);
  digitalWrite(TRIG_PIN, LOW);

  unsigned long duration = pulseIn(ECHO_PIN, HIGH, 24000UL);
  if (duration == 0) {
    return 250; // Clear / out of range
  }
  int cm = (int)(duration * 0.0343 / 2.0);
  return constrain(cm, 2, 400);
}
