const express = require('express');
const http = require('http');
const path = require('path');
const fs = require('fs');
const { execFile, spawn } = require('child_process');
const { Server } = require('socket.io');

const app = express();
const server = http.createServer(app);
const io = new Server(server, {
  cors: {
    origin: '*',
    methods: ['GET', 'POST']
  }
});

const PORT = process.env.PORT || 3000;
const PUBLIC_DIR = path.join(__dirname, 'public');
const SKETCH_DIR = path.join(__dirname, 'firmware', 'robocar_firmware');
const SKETCH_FILE = path.join(SKETCH_DIR, 'robocar_firmware.ino');

app.use(express.json());

// Auto-route root based on User-Agent (also backed by index.html client detection)
app.get('/', (req, res) => {
  const ua = req.headers['user-agent'] || '';
  const isMobile = /Android|iPhone|iPad|iPod|Mobile|Opera Mini|IEMobile/i.test(ua);
  if (req.query.role === 'car') {
    return res.sendFile(path.join(PUBLIC_DIR, 'car-phone.html'));
  }
  if (req.query.role === 'laptop') {
    return res.sendFile(path.join(PUBLIC_DIR, 'laptop-controller.html'));
  }
  if (isMobile) {
    return res.sendFile(path.join(PUBLIC_DIR, 'car-phone.html'));
  }
  return res.sendFile(path.join(PUBLIC_DIR, 'index.html'));
});

app.use(express.static(PUBLIC_DIR));

// Return Arduino Uno sketch contents for clipboard copy / preview
app.get('/api/arduino/sketch', (req, res) => {
  fs.readFile(SKETCH_FILE, 'utf8', (err, code) => {
    if (err) {
      return res.status(500).json({ ok: false, error: 'Failed to read firmware sketch.' });
    }
    res.json({ ok: true, code });
  });
});

// List connected serial ports via arduino-cli
app.get('/api/arduino/ports', (req, res) => {
  execFile('arduino-cli', ['board', 'list', '--format', 'json'], { timeout: 8000 }, (err, stdout, stderr) => {
    if (err) {
      return res.json({
        ok: false,
        ports: [],
        error: err.code === 'ENOENT'
          ? 'arduino-cli not found in PATH. Install arduino-cli to auto-detect COM/USB ports.'
          : (stderr || err.message)
      });
    }

    try {
      const parsed = JSON.parse(stdout);
      const detected = parsed.detected_ports || parsed.ports || [];
      const ports = detected
        .filter((entry) => entry && entry.port && entry.port.address)
        .map((entry) => {
          const boardName = entry.matching_boards && entry.matching_boards.length > 0
            ? entry.matching_boards[0].name
            : (entry.port.protocol_label || 'Serial Device');
          const fqbn = entry.matching_boards && entry.matching_boards.length > 0
            ? entry.matching_boards[0].fqbn
            : 'arduino:avr:uno';
          return {
            address: entry.port.address,
            protocol: entry.port.protocol || 'serial',
            label: `${entry.port.address} — ${boardName}`,
            fqbn
          };
        });

      res.json({ ok: true, ports });
    } catch (parseErr) {
      res.json({ ok: false, ports: [], error: `Failed to parse arduino-cli output: ${parseErr.message}` });
    }
  });
});

// Compile & Upload firmware/robocar_firmware/robocar_firmware.ino to Arduino Uno
app.post('/api/arduino/upload', (req, res) => {
  const { port } = req.body || {};
  if (!port || typeof port !== 'string') {
    return res.status(400).json({ ok: false, error: 'Missing COM/serial port parameter.', logs: [] });
  }

  // Basic sanitization on serial port identifier
  if (!/^[a-zA-Z0-9_./:-]+$/.test(port)) {
    return res.status(400).json({ ok: false, error: 'Invalid serial port format.', logs: [] });
  }

  const logs = [];
  const pushLog = (line) => {
    const clean = String(line).trimEnd();
    if (!clean) return;
    logs.push(clean);
    io.emit('arduino-log', clean);
  };

  pushLog(`> Compiling sketch for arduino:avr:uno...`);
  const compileProc = spawn('arduino-cli', ['compile', '--fqbn', 'arduino:avr:uno', SKETCH_DIR]);

  compileProc.stdout.on('data', (d) => d.toString().split(/\r?\n/).forEach(pushLog));
  compileProc.stderr.on('data', (d) => d.toString().split(/\r?\n/).forEach(pushLog));

  compileProc.on('error', (err) => {
    const msg = err.code === 'ENOENT'
      ? 'ERROR: arduino-cli executable not found in PATH.'
      : `ERROR: ${err.message}`;
    pushLog(msg);
    if (!res.headersSent) {
      res.status(500).json({ ok: false, error: msg, logs });
    }
  });

  compileProc.on('close', (compileCode) => {
    if (compileCode !== 0) {
      pushLog(`> Compile failed with exit code ${compileCode}.`);
      if (!res.headersSent) {
        return res.status(500).json({ ok: false, error: 'Arduino sketch compile failed.', logs });
      }
      return;
    }

    pushLog(`> Compile successful! Uploading to ${port}...`);
    const uploadProc = spawn('arduino-cli', ['upload', '-p', port, '--fqbn', 'arduino:avr:uno', SKETCH_DIR]);

    uploadProc.stdout.on('data', (d) => d.toString().split(/\r?\n/).forEach(pushLog));
    uploadProc.stderr.on('data', (d) => d.toString().split(/\r?\n/).forEach(pushLog));

    uploadProc.on('error', (err) => {
      pushLog(`ERROR: ${err.message}`);
      if (!res.headersSent) {
        res.status(500).json({ ok: false, error: err.message, logs });
      }
    });

    uploadProc.on('close', (uploadCode) => {
      if (uploadCode !== 0) {
        pushLog(`> Upload failed with exit code ${uploadCode}.`);
        if (!res.headersSent) {
          return res.status(500).json({ ok: false, error: `Upload failed (exit ${uploadCode}).`, logs });
        }
        return;
      }

      pushLog(`> Flash complete! Arduino Uno ready on ${port} at 115200 baud.`);
      if (!res.headersSent) {
        res.json({ ok: true, logs });
      }
    });
  });
});

// Track connected peer roles
const roles = new Map(); // socket.id -> 'car' | 'laptop'

function broadcastPeerStatus() {
  let carOnline = false;
  let laptopOnline = false;
  for (const role of roles.values()) {
    if (role === 'car') carOnline = true;
    if (role === 'laptop') laptopOnline = true;
  }
  io.emit('peer-status', { carOnline, laptopOnline });
}

io.on('connection', (socket) => {
  console.log(`[Socket.io] Connected: ${socket.id}`);

  socket.on('register', (role) => {
    if (role === 'car' || role === 'laptop') {
      roles.set(socket.id, role);
      console.log(`[Role] ${socket.id} registered as ${role}`);
      broadcastPeerStatus();
      socket.broadcast.emit('peer-ready', { role });
    }
  });

  // WebRTC Signaling Relay
  socket.on('offer', (payload) => {
    socket.broadcast.emit('offer', payload);
  });

  socket.on('answer', (payload) => {
    socket.broadcast.emit('answer', payload);
  });

  socket.on('ice-candidate', (payload) => {
    socket.broadcast.emit('ice-candidate', payload);
  });

  // Unified Command Channel
  socket.on('cmd', (command) => {
    io.emit('cmd', command);
  });

  // Telemetry Channel (e.g., { dist: 42 })
  socket.on('telemetry', (data) => {
    io.emit('telemetry', data);
  });

  socket.on('disconnect', () => {
    roles.delete(socket.id);
    broadcastPeerStatus();
    console.log(`[Socket.io] Disconnected: ${socket.id}`);
  });
});

server.listen(PORT, '0.0.0.0', () => {
  console.log(`GTA 5 RoboCar HUD Server listening on http://0.0.0.0:${PORT}`);
});
