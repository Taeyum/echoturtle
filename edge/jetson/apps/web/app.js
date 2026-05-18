const HEARTBEAT_INTERVAL_MS = 1000;
const FALLBACK_TIMEOUT_MS = 2000;
const SERVO_LIMIT_STEP_DEG = 5;
const SERVO_INVERT_STORAGE_KEY = "jetsonRobotControl.servoInvert";
const SERVO_FIELDS = [
  "head_x",
  "head_y",
  "front_left_x",
  "front_left_y",
  "front_right_x",
  "front_right_y",
  "rear_left_x",
  "rear_right_x",
];
const MIRROR_PAIRS = {
  front_left_x: { pair: "front_right_x", invert: true },
  front_right_x: { pair: "front_left_x", invert: true },
  front_left_y: { pair: "front_right_y", invert: false },
  front_right_y: { pair: "front_left_y", invert: false },
  rear_left_x: { pair: "rear_right_x", invert: true },
  rear_right_x: { pair: "rear_left_x", invert: true },
};
const SERVO_LABELS = {
  head_x: "Head X",
  head_y: "Head Y",
  front_left_x: "Front L X",
  front_left_y: "Front L Y",
  front_right_x: "Front R X",
  front_right_y: "Front R Y",
  rear_left_x: "Rear L X",
  rear_right_x: "Rear R X",
};
const SWIM_HEAD_X_SCALE = 0.55;
const SWIM_HEAD_Y_SCALE = 0.02;
const DEFAULT_ACTIONS = {
  discovery: { label: "발견" },
  greeting: { label: "인사" },
  help: { label: "도움 요청" },
  prompt: { label: "관심 유도" },
  sad: { label: "슬픔" },
  scold: { label: "꾸짖기" },
  success: { label: "수거 완료" },
};

const state = {
  socket: null,
  heartbeatTimer: null,
  nextControlSeq: 1,
  telemetry: null,
  actuators: null,
  speaker: null,
  motion: { status: "idle", running: false, message: null, params: {} },
  action: {
    status: "idle",
    running: false,
    current_action: null,
    last_result: null,
    available_actions: DEFAULT_ACTIONS,
  },
  actionButtonsSignature: "",
  swimMode: false,
  webLimitsSignature: null,
  drive: { left: 0, right: 0 },
  servoInvert: Object.fromEntries(SERVO_FIELDS.map((field) => [field, false])),
  limits: {
    mirrorMode: true,
    drive: {
      maxForward: 0.5,
      maxReverse: 0.5,
      maxTurn: 0.5,
    },
    servos: Object.fromEntries(
      SERVO_FIELDS.map((field) => [
        field,
        {
          min: 45,
          max: 135,
          home: 90,
        },
      ]),
    ),
  },
  servos: {
    head_x: 0,
    head_y: 0,
    front_left_x: 0,
    front_left_y: 0,
    front_right_x: 0,
    front_right_y: 0,
    rear_left_x: 0,
    rear_right_x: 0,
  },
};

const elements = {
  endpoint: document.querySelector("#endpoint"),
  connectButton: document.querySelector("#connectButton"),
  status: document.querySelector(".status"),
  statusText: document.querySelector("#statusText"),
  joystick: document.querySelector("#joystick"),
  stick: document.querySelector("#stick"),
  driveReadout: document.querySelector("#driveReadout"),
  headReadout: document.querySelector("#headReadout"),
  legReadout: document.querySelector("#legReadout"),
  payloadPreview: document.querySelector("#payloadPreview"),
  telemetryAge: document.querySelector("#telemetryAge"),
  imuStatus: document.querySelector("#imuStatus"),
  imuValues: document.querySelector("#imuValues"),
  gpsStatus: document.querySelector("#gpsStatus"),
  gpsValues: document.querySelector("#gpsValues"),
  encoderStatus: document.querySelector("#encoderStatus"),
  encoderValues: document.querySelector("#encoderValues"),
  actuatorStatus: document.querySelector("#actuatorStatus"),
  motorCurrentValues: document.querySelector("#motorCurrentValues"),
  servoAngleGrid: document.querySelector("#servoAngleGrid"),
  speakerStatus: document.querySelector("#speakerStatus"),
  speakerValues: document.querySelector("#speakerValues"),
  speakerRefreshButton: document.querySelector("#speakerRefreshButton"),
  speakerConnectButton: document.querySelector("#speakerConnectButton"),
  speakerWavSelect: document.querySelector("#speakerWavSelect"),
  speakerPlayButton: document.querySelector("#speakerPlayButton"),
  actionButtons: document.querySelector("#actionButtons"),
  actionStatus: document.querySelector("#actionStatus"),
  limitsStatus: document.querySelector("#limitsStatus"),
  loadLimitsButton: document.querySelector("#loadLimitsButton"),
  saveLimitsButton: document.querySelector("#saveLimitsButton"),
  mirrorMode: document.querySelector("#mirrorMode"),
  maxForwardSpeed: document.querySelector("#maxForwardSpeed"),
  maxReverseSpeed: document.querySelector("#maxReverseSpeed"),
  maxTurnSpeed: document.querySelector("#maxTurnSpeed"),
  servoLimitRows: document.querySelector("#servoLimitRows"),
  panicButton: document.querySelector("#panicButton"),
  centerHeadButton: document.querySelector("#centerHeadButton"),
  centerLegsButton: document.querySelector("#centerLegsButton"),
  swimModeToggle: document.querySelector("#swimModeToggle"),
  swimStatus: document.querySelector("#swimStatus"),
};

const sliderIds = {
  head_x: "headX",
  head_y: "headY",
  front_left_x: "frontLeftX",
  front_left_y: "frontLeftY",
  front_right_x: "frontRightX",
  front_right_y: "frontRightY",
  rear_left_x: "rearLeftX",
  rear_right_x: "rearRightX",
};

function defaultEndpoint() {
  const host = window.location.hostname || "127.0.0.1";
  return `ws://${host}:8765`;
}

function clamp(value) {
  return Math.max(-1, Math.min(1, Number(value) || 0));
}

function clampRange(value, min, max) {
  return Math.max(min, Math.min(max, Number(value) || 0));
}

function clampServoLimitAngle(value, min = 0, max = 180) {
  const angle = clampRange(value, min, max);
  const stepped = Math.round(angle / SERVO_LIMIT_STEP_DEG) * SERVO_LIMIT_STEP_DEG;
  return clampRange(stepped, min, max);
}

function setStatus(status, text) {
  elements.status.dataset.state = status;
  elements.statusText.textContent = text;
}

function buildPayload(seq = state.nextControlSeq) {
  const drive = limitedDrive();
  const servos = limitedServoPayload();
  if (state.swimMode) {
    Object.assign(servos, swimHeadPayload(drive));
  }
  return {
    type: "control",
    seq,
    timestamp: Date.now(),
    drive: {
      left: Number(drive.left.toFixed(3)),
      right: Number(drive.right.toFixed(3)),
    },
    head: {
      x: servos.head_x,
      y: servos.head_y,
    },
    front_left: {
      x: servos.front_left_x,
      y: servos.front_left_y,
    },
    front_right: {
      x: servos.front_right_x,
      y: servos.front_right_y,
    },
    rear_left: {
      x: servos.rear_left_x,
    },
    rear_right: {
      x: servos.rear_right_x,
    },
    motion: {
      swim: {
        enabled: state.swimMode,
        params: swimModeParams(),
        limits: limitsPayload(),
      },
    },
  };
}

function swimModeParams() {
  return {
    cycle_sec: 3.0,
    center_mode: "range-mid",
    prepare_sec: 0.0,
    update_hz: 60.0,
    rear: true,
    home_on_exit: false,
    cycles: 0.0,
    drive_linked: true,
    linked_speed_scale: 2.8,
  };
}

function limitedDrive() {
  const forward = clamp((state.drive.left + state.drive.right) / 2);
  const turn = clamp((state.drive.left - state.drive.right) / 2);
  const limitedForward =
    forward >= 0
      ? Math.min(forward, state.limits.drive.maxForward)
      : Math.max(forward, -state.limits.drive.maxReverse);
  const limitedTurn = Math.max(
    -state.limits.drive.maxTurn,
    Math.min(state.limits.drive.maxTurn, turn),
  );
  return {
    left: clamp(limitedForward + limitedTurn),
    right: clamp(limitedForward - limitedTurn),
  };
}

function limitedServoPayload() {
  return Object.fromEntries(
    SERVO_FIELDS.map((field) => [field, Number(limitedServoNormalized(field).toFixed(3))]),
  );
}

function swimHeadPayload(drive) {
  const forward = clamp((drive.left + drive.right) / 2);
  const turn = clamp((drive.left - drive.right) / 2);
  const forwardLimit = forward >= 0 ? state.limits.drive.maxForward : state.limits.drive.maxReverse;
  const normalizedForward = forwardLimit > 0 ? forward / forwardLimit : 0;
  const normalizedTurn = state.limits.drive.maxTurn > 0 ? turn / state.limits.drive.maxTurn : 0;
  const headX = servoInputToValue("head_x", normalizedTurn * SWIM_HEAD_X_SCALE);
  const headY = servoInputToValue("head_y", normalizedForward * SWIM_HEAD_Y_SCALE);
  return {
    head_x: Number(limitedServoNormalizedValue("head_x", headX).toFixed(3)),
    head_y: Number(limitedServoNormalizedValue("head_y", headY).toFixed(3)),
  };
}

function limitedServoNormalized(field) {
  return limitedServoNormalizedValue(field, state.servos[field]);
}

function limitedServoNormalizedValue(field, value) {
  const limit = state.limits.servos[field];
  const angle = normalizedToAngle(value);
  const limitedAngle = Math.max(limit.min, Math.min(limit.max, angle));
  return angleToNormalized(limitedAngle);
}

function servoInputToValue(field, value) {
  const clamped = clamp(value);
  return state.servoInvert[field] ? -clamped : clamped;
}

function servoValueToInput(field, value) {
  const clamped = clamp(value);
  return state.servoInvert[field] ? -clamped : clamped;
}

function normalizedToAngle(value) {
  return (clamp(value) + 1) * 90;
}

function angleToNormalized(angle) {
  return clamp(Number(angle) / 90 - 1);
}

function formatAngle(angle) {
  const number = Number(angle);
  if (!Number.isFinite(number)) {
    return "-";
  }
  return `${Math.round(number)} deg`;
}

function formatSpeed(speed) {
  const number = Number(speed);
  if (!Number.isFinite(number)) {
    return "0.00";
  }
  return number.toFixed(2);
}

function loadServoInvertSettings() {
  try {
    const saved = JSON.parse(window.localStorage.getItem(SERVO_INVERT_STORAGE_KEY) || "{}");
    for (const field of SERVO_FIELDS) {
      if (typeof saved[field] === "boolean") {
        state.servoInvert[field] = saved[field];
      }
    }
  } catch (error) {
    console.warn("servo invert settings load failed", error);
  }
}

function saveServoInvertSettings() {
  try {
    window.localStorage.setItem(SERVO_INVERT_STORAGE_KEY, JSON.stringify(state.servoInvert));
  } catch (error) {
    console.warn("servo invert settings save failed", error);
  }
}

function setServoInvert(field, inverted) {
  if (!SERVO_FIELDS.includes(field)) {
    return;
  }
  const inputValue = servoValueToInput(field, state.servos[field]);
  state.servoInvert[field] = Boolean(inverted);
  state.servos[field] = servoInputToValue(field, inputValue);
  saveServoInvertSettings();
  render();
  sendCurrentState();
}

function localServoAngle(field) {
  return normalizedToAngle(limitedServoNormalized(field));
}

function currentServoAngle(field) {
  const serverAngle = state.actuators?.servos?.[field]?.angle_deg;
  if (serverAngle !== undefined && serverAngle !== null && Number.isFinite(Number(serverAngle))) {
    return Number(serverAngle);
  }
  return localServoAngle(field);
}

function currentMotorSpeed(side) {
  const serverSpeed = state.actuators?.motors?.[side]?.speed;
  if (serverSpeed !== undefined && serverSpeed !== null && Number.isFinite(Number(serverSpeed))) {
    return Number(serverSpeed);
  }
  return limitedDrive()[side] || 0;
}

function buildHeartbeat() {
  return {
    type: "heartbeat",
    timestamp: Date.now(),
    last_control_seq: state.nextControlSeq - 1,
    fallback_timeout_ms: FALLBACK_TIMEOUT_MS,
  };
}

function buildSpeakerCommand(action, extra = {}) {
  return {
    type: "speaker",
    timestamp: Date.now(),
    action,
    ...extra,
  };
}

function limitsPayload() {
  return {
    mirrorMode: state.limits.mirrorMode,
    drive: {
      maxForward: state.limits.drive.maxForward,
      maxReverse: state.limits.drive.maxReverse,
      maxTurn: state.limits.drive.maxTurn,
    },
    servos: Object.fromEntries(
      SERVO_FIELDS.map((field) => [
        field,
        {
          min: state.limits.servos[field].min,
          max: state.limits.servos[field].max,
          home: state.limits.servos[field].home,
        },
      ]),
    ),
  };
}

function setLimitsStatus(text) {
  if (elements.limitsStatus) {
    elements.limitsStatus.textContent = text;
  }
}

function webLimitsSignature(limits) {
  return JSON.stringify(limits || {});
}

async function loadWebLimits() {
  setLimitsStatus("loading");
  try {
    const response = await fetch("/api/web-limits", { cache: "no-store" });
    const payload = await response.json();
    if (!response.ok || payload.status !== "ok") {
      throw new Error(payload.error || `HTTP ${response.status}`);
    }
    applyWebLimits(payload.limits);
    setLimitsStatus(payload.profile || "loaded");
  } catch (error) {
    console.error("limits load failed", error);
    setLimitsStatus("load failed");
  }
}

async function saveWebLimits() {
  setLimitsStatus("saving");
  try {
    const response = await fetch("/api/web-limits", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ limits: limitsPayload() }),
    });
    const payload = await response.json();
    if (!response.ok || payload.status !== "ok") {
      throw new Error(payload.error || `HTTP ${response.status}`);
    }
    applyWebLimits(payload.limits);
    setLimitsStatus("saved");
  } catch (error) {
    console.error("limits save failed", error);
    setLimitsStatus("save failed");
  }
}

function applyWebLimits(limits) {
  if (!limits) {
    return;
  }
  if (typeof limits.mirrorMode === "boolean") {
    state.limits.mirrorMode = limits.mirrorMode;
    elements.mirrorMode.checked = limits.mirrorMode;
  }
  if (limits.drive) {
    state.limits.drive.maxForward = clampRange(limits.drive.maxForward, 0.1, 1);
    state.limits.drive.maxReverse = clampRange(limits.drive.maxReverse, 0.1, 1);
    state.limits.drive.maxTurn = clampRange(limits.drive.maxTurn, 0.1, 1);
    elements.maxForwardSpeed.value = String(state.limits.drive.maxForward);
    elements.maxReverseSpeed.value = String(state.limits.drive.maxReverse);
    elements.maxTurnSpeed.value = String(state.limits.drive.maxTurn);
  }
  if (limits.servos) {
    for (const field of SERVO_FIELDS) {
      const source = limits.servos[field];
      if (!source) {
        continue;
      }
      updateServoLimit(field, "min", source.min);
      updateServoLimit(field, "max", source.max);
      updateServoLimit(field, "home", source.home);
    }
  }
  state.webLimitsSignature = webLimitsSignature(limitsPayload());
  render();
  sendCurrentState();
}

function applyServerWebLimits(limits) {
  if (!limits) {
    return;
  }
  const signature = webLimitsSignature(limits);
  if (signature === state.webLimitsSignature) {
    return;
  }
  applyWebLimits(limits);
  state.webLimitsSignature = signature;
  setLimitsStatus("synced");
}

function sendPayload(payload) {
  if (!state.socket || state.socket.readyState !== WebSocket.OPEN) {
    return false;
  }
  state.socket.send(JSON.stringify(payload));
  return true;
}

function sendCurrentState() {
  const payload = buildPayload(state.nextControlSeq);
  if (!sendPayload(payload)) {
    return false;
  }
  state.nextControlSeq += 1;
  render();
  return true;
}

function sendHeartbeat() {
  return sendPayload(buildHeartbeat());
}

function startHeartbeat() {
  stopHeartbeat();
  state.heartbeatTimer = window.setInterval(sendHeartbeat, HEARTBEAT_INTERVAL_MS);
  sendHeartbeat();
}

function stopHeartbeat() {
  if (state.heartbeatTimer) {
    window.clearInterval(state.heartbeatTimer);
    state.heartbeatTimer = null;
  }
}

function connect() {
  if (state.socket && state.socket.readyState === WebSocket.OPEN) {
    disconnect();
    return;
  }

  setStatus("connecting", "Connecting");
  const socket = new WebSocket(elements.endpoint.value.trim() || defaultEndpoint());
  state.socket = socket;

  socket.addEventListener("open", () => {
    setStatus("online", "Connected");
    elements.connectButton.textContent = "Disconnect";
    startHeartbeat();
    sendCurrentState();
    sendSpeakerCommand("status");
  });

  socket.addEventListener("message", (event) => {
    handleServerMessage(event.data);
  });

  socket.addEventListener("close", () => {
    stopHeartbeat();
    if (state.socket === socket) {
      state.socket = null;
    }
    elements.connectButton.textContent = "Connect";
    setStatus("offline", "Disconnected");
  });

  socket.addEventListener("error", () => {
    setStatus("offline", "Connection Error");
  });
}

function handleServerMessage(raw) {
  let message;
  try {
    message = JSON.parse(raw);
  } catch {
    return;
  }
  if (message.type === "speaker_ack") {
    if (message.speaker) {
      state.speaker = message.speaker;
      renderSpeaker();
    }
    return;
  }

  if (message.type === "motion_ack") {
    if (message.motion) {
      state.motion = message.motion;
    }
    renderMotion();
    return;
  }

  if (message.type === "action_ack") {
    if (message.action_status) {
      state.action = message.action_status;
    }
    renderAction();
    return;
  }

  if (message.type !== "telemetry") {
    return;
  }
  state.telemetry = message;
  state.actuators = message.actuators || null;
  if (message.motion) {
    state.motion = message.motion;
  }
  if (message.action) {
    state.action = message.action;
  }
  applyServerWebLimits(message.web_limits);
  if (message.speaker) {
    state.speaker = message.speaker;
  }
  renderTelemetry();
  renderActuators();
  renderSpeaker();
}

function disconnect() {
  stopDrive();
  sendCurrentState();
  if (state.socket) {
    state.socket.close();
  }
}

function updateDriveFromVector(x, y) {
  const forward = clamp(-y);
  const turn = clamp(x);
  setDrive(clamp(forward + turn), clamp(forward - turn));
}

function updateStick(x, y) {
  const rect = elements.joystick.getBoundingClientRect();
  const radius = rect.width / 2;
  const offsetX = clamp(x) * radius * 0.78;
  const offsetY = clamp(y) * radius * 0.78;
  elements.stick.style.transform = `translate(calc(-50% + ${offsetX}px), calc(-50% + ${offsetY}px))`;
}

function handleJoystickPointer(event) {
  const rect = elements.joystick.getBoundingClientRect();
  const x = clamp(((event.clientX - rect.left) / rect.width - 0.5) * 2);
  const y = clamp(((event.clientY - rect.top) / rect.height - 0.5) * 2);
  updateStick(x, y);
  updateDriveFromVector(x, y);
}

function setDrive(left, right, forceSend = false) {
  const nextLeft = clamp(left);
  const nextRight = clamp(right);
  const changed = state.drive.left !== nextLeft || state.drive.right !== nextRight;
  state.drive.left = nextLeft;
  state.drive.right = nextRight;
  render();
  if (changed || forceSend) {
    sendCurrentState();
  }
  return changed;
}

function stopDrive(forceSend = false) {
  state.drive.left = 0;
  state.drive.right = 0;
  updateStick(0, 0);
  render();
  if (forceSend) {
    sendCurrentState();
  }
}

function stopAll() {
  setSwimMode(false, false);
  stopDrive();
  for (const key of Object.keys(state.servos)) {
    setServoValue(key, angleToNormalized(state.limits.servos[key].home), true);
  }
  render();
  sendCurrentState();
}

function centerHead() {
  for (const key of ["head_x", "head_y"]) {
    setServoValue(key, angleToNormalized(state.limits.servos[key].home), true);
  }
  render();
  sendCurrentState();
}

function centerLegs() {
  setSwimMode(false, false);
  for (const key of Object.keys(state.servos).filter((item) => !item.startsWith("head"))) {
    setServoValue(key, angleToNormalized(state.limits.servos[key].home), true);
  }
  render();
  sendCurrentState();
}

function setButtonDrive(action, active) {
  if (!active || action === "stop") {
    stopDrive(true);
    return;
  }

  const speed = 0.55;
  const turns = {
    forward: [speed, speed],
    backward: [-speed, -speed],
    left: [-speed, speed],
    right: [speed, -speed],
  };
  const [left, right] = turns[action] || [0, 0];
  setDrive(left, right);
}

function handleKeyboard(event, active) {
  const key = event.key.toLowerCase();
  const actions = {
    arrowup: "forward",
    w: "forward",
    arrowdown: "backward",
    s: "backward",
    arrowleft: "left",
    a: "left",
    arrowright: "right",
    d: "right",
    " ": "stop",
  };
  if (!actions[key]) {
    return;
  }
  event.preventDefault();
  if (active && event.repeat) {
    return;
  }
  setButtonDrive(actions[key], active);
}

function render() {
  const drive = limitedDrive();
  const head = displayHeadPayload(drive);
  elements.driveReadout.textContent =
    `L ${drive.left.toFixed(2)} / R ${drive.right.toFixed(2)}`;
  elements.headReadout.textContent =
    `X ${formatAngle(normalizedToAngle(head.head_x))} / Y ${formatAngle(normalizedToAngle(head.head_y))}`;
  elements.legReadout.textContent =
    `FL ${formatAngle(localServoAngle("front_left_y"))} / FR ${formatAngle(localServoAngle("front_right_y"))}`;
  elements.payloadPreview.textContent = JSON.stringify(buildPayload(), null, 2);
  renderServoLimitInputs();
  renderServoJoysticks();
  renderTelemetry();
  renderActuators();
  renderSpeaker();
  renderAction();
  renderMotion();
}

function displayHeadPayload(drive) {
  if (state.swimMode) {
    return swimHeadPayload(drive);
  }
  return {
    head_x: limitedServoNormalized("head_x"),
    head_y: limitedServoNormalized("head_y"),
  };
}

function renderTelemetry() {
  const telemetry = state.telemetry;
  if (!telemetry) {
    elements.telemetryAge.textContent = "waiting";
    return;
  }

  const ageMs = Math.max(0, Date.now() - telemetry.timestamp);
  elements.telemetryAge.textContent = `${(ageMs / 1000).toFixed(1)}s ago`;
  renderSensorStatus(elements.imuStatus, telemetry.imu);
  renderSensorStatus(elements.gpsStatus, telemetry.gps);
  renderSensorStatus(elements.encoderStatus, telemetry.encoder);
  elements.imuValues.textContent = formatSensorJson(telemetry.imu);
  elements.gpsValues.textContent = formatSensorJson(telemetry.gps);
  elements.encoderValues.textContent = formatSensorJson(telemetry.encoder);
}

function renderActuators() {
  if (!elements.actuatorStatus || !elements.motorCurrentValues || !elements.servoAngleGrid) {
    return;
  }
  const source = state.actuators ? "server" : "local";
  elements.actuatorStatus.textContent = source;
  elements.actuatorStatus.dataset.state = state.actuators?.status || source;
  elements.motorCurrentValues.innerHTML = `
    <div>
      <span>Left motor</span>
      <strong>${formatSpeed(currentMotorSpeed("left"))}</strong>
    </div>
    <div>
      <span>Right motor</span>
      <strong>${formatSpeed(currentMotorSpeed("right"))}</strong>
    </div>
  `;
  elements.servoAngleGrid.innerHTML = SERVO_FIELDS.map((field) => {
    const servo = state.actuators?.servos?.[field];
    const inverted = servo?.inverted ? " data-inverted=\"true\"" : "";
    return `
      <div class="servo-angle-chip"${inverted}>
        <span>${SERVO_LABELS[field]}</span>
        <strong>${formatAngle(currentServoAngle(field))}</strong>
      </div>
    `;
  }).join("");
}

function renderSpeaker() {
  const speaker = state.speaker;
  if (!speaker) {
    elements.speakerStatus.textContent = "unknown";
    elements.speakerStatus.dataset.state = "unknown";
    elements.speakerValues.textContent = "-";
    return;
  }
  elements.speakerStatus.textContent = speaker.status || "unknown";
  elements.speakerStatus.dataset.state = speaker.status || "unknown";
  elements.speakerValues.textContent = formatSensorJson(speaker);
  renderSpeakerWavOptions();
}

function renderSpeakerWavOptions() {
  const select = elements.speakerWavSelect;
  if (!select) {
    return;
  }
  const current = select.value;
  const wavs = Array.isArray(state.speaker?.available_wavs) ? state.speaker.available_wavs : [];
  select.innerHTML = "";
  if (!wavs.length) {
    const option = document.createElement("option");
    option.value = "";
    option.textContent = "No WAV files found";
    select.appendChild(option);
    select.disabled = true;
    return;
  }
  for (const wav of wavs) {
    const option = document.createElement("option");
    option.value = wav;
    option.textContent = wav;
    select.appendChild(option);
  }
  select.disabled = false;
  if (wavs.includes(current)) {
    select.value = current;
  }
}

function sendSpeakerCommand(action, payload = {}) {
  return sendPayload(buildSpeakerCommand(action, payload));
}

function sendActionCommand(actionName) {
  if (!actionName) {
    return false;
  }
  if (state.swimMode) {
    setSwimMode(false, false);
  }
  const sent = sendPayload({
    type: "action",
    timestamp: Date.now(),
    action: actionName,
    limits: limitsPayload(),
  });
  if (sent) {
    state.action = {
      status: "starting",
      running: true,
      current_action: actionName,
      last_result: null,
    };
    renderAction();
  }
  return sent;
}

function renderAction() {
  if (!elements.actionStatus || !elements.actionButtons) {
    return;
  }
  const action = state.action || {};
  const status = action.status || "idle";
  const current = action.current_action || action.last_result?.action || "";
  elements.actionStatus.textContent = current ? `${current}: ${status}` : status;
  elements.actionStatus.dataset.state = status;
  renderActionButtons(action.available_actions || DEFAULT_ACTIONS, status === "running" || status === "starting");
}

function renderActionButtons(actions, disabled) {
  const entries = Object.entries(actions || DEFAULT_ACTIONS).sort(([leftName, left], [rightName, right]) => {
    const leftLabel = left?.label || leftName;
    const rightLabel = right?.label || rightName;
    return leftLabel.localeCompare(rightLabel, "ko");
  });
  const signature = JSON.stringify(entries.map(([name, action]) => [name, action?.label || name]));
  if (signature !== state.actionButtonsSignature) {
    elements.actionButtons.innerHTML = "";
    for (const [name, action] of entries) {
      const button = document.createElement("button");
      button.type = "button";
      button.dataset.action = name;
      button.textContent = action?.label || name;
      elements.actionButtons.appendChild(button);
    }
    state.actionButtonsSignature = signature;
  }
  elements.actionButtons.querySelectorAll("button[data-action]").forEach((button) => {
    button.disabled = disabled;
  });
}

function renderMotion() {
  if (!elements.swimStatus || !elements.swimModeToggle) {
    return;
  }
  elements.swimModeToggle.checked = state.swimMode;
  const status = state.motion?.status || "idle";
  if (state.swimMode && status === "running") {
    const drive = state.motion?.drive;
    if (drive) {
      elements.swimStatus.textContent = `linked L ${Number(drive.left || 0).toFixed(2)} / R ${Number(drive.right || 0).toFixed(2)}`;
      return;
    }
    elements.swimStatus.textContent = "linked";
    return;
  }
  elements.swimStatus.textContent = state.swimMode ? "arming" : status;
}

function setSwimMode(enabled, send = true) {
  state.swimMode = Boolean(enabled);
  if (!state.swimMode) {
    state.motion = { status: "idle", running: false, message: null, params: {} };
  }
  if (elements.swimModeToggle) {
    elements.swimModeToggle.checked = state.swimMode;
  }
  render();
  if (send) {
    sendCurrentState();
  }
}

async function sendSwimCommand(action, params = {}) {
  try {
    const response = await fetch("/api/swim", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ action, params, limits: state.limits }),
    });
    const payload = await response.json();
    if (response.ok && payload.status === "ok") {
      state.motion = payload.motion || { status: "idle", running: false, message: null, params: {} };
    } else {
      state.motion = {
        status: "error",
        running: false,
        message: payload.error || `HTTP ${response.status}`,
        params: {},
      };
    }
  } catch (error) {
    state.motion = {
      status: "error",
      running: false,
      message: error?.message || String(error),
      params: {},
    };
  }
  render();
}

function renderSensorStatus(element, value) {
  element.textContent = value?.status || "unknown";
  element.dataset.state = value?.status || "unknown";
}

function formatSensorJson(value) {
  if (!value) {
    return "-";
  }
  return JSON.stringify(value, null, 2);
}

function bindSliders() {
  for (const [key, id] of Object.entries(sliderIds)) {
    const slider = document.querySelector(`#${id}`);
    if (!slider) {
      continue;
    }
    slider.addEventListener("input", () => {
      setServoInputValue(key, slider.value);
      render();
      sendCurrentState();
    });
  }
}

function setServoValue(field, value) {
  state.servos[field] = clamp(value);
  const slider = document.querySelector(`#${sliderIds[field]}`);
  if (slider) {
    slider.value = String(servoValueToInput(field, state.servos[field]));
  }
}

function setServoInputValue(field, value, skipMirror = false) {
  const inputValue = clamp(value);
  setServoValue(field, servoInputToValue(field, inputValue));
  if (!skipMirror && state.limits.mirrorMode) {
    const mirror = mirrorFor(field);
    if (mirror) {
      setServoInputValue(mirror.pair, mirrorServoValue(inputValue, mirror), true);
    }
  }
}

function mirrorFor(field) {
  return MIRROR_PAIRS[field] || null;
}

function mirrorServoValue(value, mirror) {
  const clamped = clamp(value);
  return mirror.invert ? -clamped : clamped;
}

function bindLimits() {
  renderServoLimitRows();
  elements.mirrorMode.addEventListener("change", () => {
    state.limits.mirrorMode = elements.mirrorMode.checked;
  });
  elements.maxForwardSpeed.addEventListener("input", () => {
    state.limits.drive.maxForward = clampRange(elements.maxForwardSpeed.value, 0.1, 1);
    render();
    sendCurrentState();
  });
  elements.maxReverseSpeed.addEventListener("input", () => {
    state.limits.drive.maxReverse = clampRange(elements.maxReverseSpeed.value, 0.1, 1);
    render();
    sendCurrentState();
  });
  elements.maxTurnSpeed.addEventListener("input", () => {
    state.limits.drive.maxTurn = clampRange(elements.maxTurnSpeed.value, 0.1, 1);
    render();
    sendCurrentState();
  });
}

function renderServoLimitRows() {
  elements.servoLimitRows.innerHTML = "";
  const header = document.createElement("div");
  header.className = "servo-limit-row servo-limit-header";
  header.innerHTML = `
    <span>Servo</span>
    <span>Min</span>
    <span>Max</span>
    <span>Now</span>
    <span>Home</span>
    <span>Rev</span>
    <span></span>
  `;
  elements.servoLimitRows.appendChild(header);
  for (const field of SERVO_FIELDS) {
    const row = document.createElement("div");
    row.className = "servo-limit-row";
    row.dataset.servo = field;
    row.innerHTML = `
      <span>${SERVO_LABELS[field]}</span>
      <input data-limit="min" type="number" min="0" max="180" step="${SERVO_LIMIT_STEP_DEG}" value="${state.limits.servos[field].min}" aria-label="${SERVO_LABELS[field]} min" />
      <input data-limit="max" type="number" min="0" max="180" step="${SERVO_LIMIT_STEP_DEG}" value="${state.limits.servos[field].max}" aria-label="${SERVO_LABELS[field]} max" />
      <span class="servo-current-angle" data-current-angle></span>
      <input data-limit="home" type="number" min="0" max="180" step="${SERVO_LIMIT_STEP_DEG}" value="${state.limits.servos[field].home}" aria-label="${SERVO_LABELS[field]} home" />
      <input data-servo-invert type="checkbox" aria-label="${SERVO_LABELS[field]} reverse direction" />
      <button data-home="${field}" type="button">Home</button>
    `;
    elements.servoLimitRows.appendChild(row);
  }

  elements.servoLimitRows.querySelectorAll("input[data-limit]").forEach((input) => {
    input.addEventListener("change", () => {
      const field = input.closest(".servo-limit-row").dataset.servo;
      updateServoLimit(field, input.dataset.limit, input.value);
      render();
      sendCurrentState();
    });
    input.addEventListener("keydown", (event) => {
      if (event.key === "Enter") {
        input.blur();
      }
    });
  });

  elements.servoLimitRows.querySelectorAll("button[data-home]").forEach((button) => {
    button.addEventListener("click", () => {
      const field = button.dataset.home;
      setServoValue(field, angleToNormalized(state.limits.servos[field].home), true);
      render();
      sendCurrentState();
    });
  });
  elements.servoLimitRows.querySelectorAll("input[data-servo-invert]").forEach((input) => {
    input.addEventListener("change", () => {
      const field = input.closest(".servo-limit-row").dataset.servo;
      setServoInvert(field, input.checked);
    });
  });
  renderServoLimitInputs();
}

function updateServoLimit(field, key, rawValue) {
  const limit = state.limits.servos[field];
  const value = clampServoLimitAngle(rawValue);
  limit[key] = value;
  if (limit.min > limit.max) {
    if (key === "min") {
      limit.max = limit.min;
    } else {
      limit.min = limit.max;
    }
  }
  limit.home = clampServoLimitAngle(limit.home, limit.min, limit.max);
}

function renderServoLimitInputs() {
  elements.servoLimitRows.querySelectorAll(".servo-limit-row").forEach((row) => {
    const field = row.dataset.servo;
    if (!field) {
      return;
    }
    const limit = state.limits.servos[field];
    row.querySelector('[data-limit="min"]').value = String(limit.min);
    row.querySelector('[data-limit="max"]').value = String(limit.max);
    row.querySelector('[data-limit="home"]').value = String(limit.home);
    row.querySelector("[data-servo-invert]").checked = Boolean(state.servoInvert[field]);
    row.querySelector("[data-current-angle]").textContent = formatAngle(currentServoAngle(field));
  });
}

function bindJoystick() {
  elements.joystick.addEventListener("dragstart", (event) => {
    event.preventDefault();
  });
  elements.joystick.addEventListener("pointerdown", (event) => {
    event.preventDefault();
    elements.joystick.setPointerCapture(event.pointerId);
    handleJoystickPointer(event);
  });
  elements.joystick.addEventListener("pointermove", (event) => {
    if (event.buttons) {
      event.preventDefault();
      handleJoystickPointer(event);
    }
  });
  elements.joystick.addEventListener("pointerup", (event) => {
    event.preventDefault();
    if (elements.joystick.hasPointerCapture(event.pointerId)) {
      elements.joystick.releasePointerCapture(event.pointerId);
    }
    stopDrive(true);
  });
  elements.joystick.addEventListener("pointercancel", (event) => {
    if (elements.joystick.hasPointerCapture(event.pointerId)) {
      elements.joystick.releasePointerCapture(event.pointerId);
    }
    stopDrive(true);
  });
}

function bindServoJoysticks() {
  document.querySelectorAll(".servo-joystick").forEach((joystick) => {
    joystick.addEventListener("dragstart", (event) => {
      event.preventDefault();
    });
    joystick.addEventListener("pointerdown", (event) => {
      event.preventDefault();
      joystick.setPointerCapture(event.pointerId);
      handleServoJoystickPointer(joystick, event);
    });
    joystick.addEventListener("pointermove", (event) => {
      if (event.buttons) {
        event.preventDefault();
        handleServoJoystickPointer(joystick, event);
      }
    });
    joystick.addEventListener("pointerup", (event) => {
      if (joystick.hasPointerCapture(event.pointerId)) {
        joystick.releasePointerCapture(event.pointerId);
      }
    });
    joystick.addEventListener("pointercancel", (event) => {
      if (joystick.hasPointerCapture(event.pointerId)) {
        joystick.releasePointerCapture(event.pointerId);
      }
    });
  });
}

function handleServoJoystickPointer(joystick, event) {
  const rect = joystick.getBoundingClientRect();
  const x = clamp(((event.clientX - rect.left) / rect.width - 0.5) * 2);
  const y = clamp((0.5 - (event.clientY - rect.top) / rect.height) * 2);
  setServoInputValue(joystick.dataset.xServo, x);
  setServoInputValue(joystick.dataset.yServo, y);
  render();
  sendCurrentState();
}

function renderServoJoysticks() {
  document.querySelectorAll(".servo-joystick").forEach((joystick) => {
    const x = servoValueToInput(
      joystick.dataset.xServo,
      limitedServoNormalized(joystick.dataset.xServo),
    );
    const y = servoValueToInput(
      joystick.dataset.yServo,
      limitedServoNormalized(joystick.dataset.yServo),
    );
    const stick = joystick.querySelector(".servo-joystick-stick");
    const rect = joystick.getBoundingClientRect();
    const radius = rect.width / 2;
    const offsetX = x * radius * 0.72;
    const offsetY = -y * radius * 0.72;
    stick.style.transform = `translate(calc(-50% + ${offsetX}px), calc(-50% + ${offsetY}px))`;
  });
}

function bindButtons() {
  elements.connectButton.addEventListener("click", connect);
  elements.panicButton.addEventListener("click", stopAll);
  elements.centerHeadButton.addEventListener("click", centerHead);
  elements.centerLegsButton.addEventListener("click", centerLegs);
  elements.swimModeToggle.addEventListener("change", () => {
    setSwimMode(elements.swimModeToggle.checked);
  });
  elements.actionButtons.addEventListener("click", (event) => {
    const button = event.target.closest("button[data-action]");
    if (!button) {
      return;
    }
    sendActionCommand(button.dataset.action);
  });
  elements.loadLimitsButton.addEventListener("click", loadWebLimits);
  elements.saveLimitsButton.addEventListener("click", saveWebLimits);
  elements.speakerRefreshButton.addEventListener("click", () => {
    sendSpeakerCommand("status");
  });
  elements.speakerConnectButton.addEventListener("click", () => {
    sendSpeakerCommand("connect", { pair: false, set_default_sink: true });
  });
  elements.speakerPlayButton.addEventListener("click", () => {
    const selectedWav = (elements.speakerWavSelect?.value || "").trim();
    if (!selectedWav) {
      return;
    }
    sendSpeakerCommand("play_wav", {
      sound_path: selectedWav,
      warmup: true,
    });
  });

  document.querySelectorAll("[data-drive]").forEach((button) => {
    button.addEventListener("pointerdown", () => setButtonDrive(button.dataset.drive, true));
    button.addEventListener("pointerup", () => setButtonDrive(button.dataset.drive, false));
    button.addEventListener("pointerleave", () => setButtonDrive(button.dataset.drive, false));
  });

  window.addEventListener("keydown", (event) => handleKeyboard(event, true));
  window.addEventListener("keyup", (event) => handleKeyboard(event, false));
  window.addEventListener("beforeunload", () => {
    stopDrive(true);
  });
}

elements.endpoint.value = defaultEndpoint();
loadServoInvertSettings();
bindLimits();
bindSliders();
bindJoystick();
bindServoJoysticks();
bindButtons();
render();
renderSpeaker();
loadWebLimits();
