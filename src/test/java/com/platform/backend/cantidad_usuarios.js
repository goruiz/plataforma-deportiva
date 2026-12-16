import http from 'k6/http';
import { check, sleep, group, fail } from 'k6';

// Uso (desde esta carpeta):
//   k6 run cantidad_usuarios.js                          -> carga normal (hasta 200 usuarios), solo lecturas
//   k6 run -e K6_MODE=stress cantidad_usuarios.js        -> busca el punto de quiebre (200 -> 1000 usuarios)
//   k6 run -e K6_MODE=smoke  cantidad_usuarios.js        -> 1 usuario, 15 s: comprueba que el script funciona
//   k6 run -e K6_WRITES=true cantidad_usuarios.js        -> además crea y borra un equipo por iteración
// Los modos y K6_WRITES se pueden combinar.

// Escribe aquí tus credenciales de administrador del panel (o usa K6_EMAIL / K6_PASSWORD, que tienen prioridad).
// No subas este archivo a git con la contraseña real.
const EMAIL = __ENV.K6_EMAIL || 'untalwal2@gmail.com';
const PASSWORD = __ENV.K6_PASSWORD || 'untalwal2@gmail.com1A';

const BASE_URL = __ENV.K6_BASE_URL || 'http://localhost:8080/api';
const MODE = __ENV.K6_MODE || 'load';
const WITH_WRITES = __ENV.K6_WRITES === 'true';

// Prefijo de todo lo que la prueba crea, para poder reconocerlo después.
const TEST_DATA_PREFIX = 'k6-';

// Endpoints que usa el panel al navegar (todos protegidos con JWT).
const READ_ENDPOINTS = [
  { name: 'Menú', path: '/menu/for-current-user' },
  { name: 'Eventos', path: '/events' },
  { name: 'Equipos', path: '/teams' },
  { name: 'Categorías', path: '/categories' },
  { name: 'Formatos de evento', path: '/event-formats' },
  { name: 'Feriados', path: '/holidays' },
  { name: 'Complejos', path: '/sport-complexes' },
  { name: 'Usuarios (admins)', path: '/users/admins?page=0&size=20' },
];

const STRESS_LEVELS = [200, 400, 600, 800, 1000];
const STRESS_LEVEL_DURATION_SECONDS = 60;
const STRESS_GAP_SECONDS = 10;

const LOAD_STAGES = [
  { duration: '30s', target: 10 },
  { duration: '1m', target: 50 },
  { duration: '1m', target: 100 },
  { duration: '1m', target: 200 },
  { duration: '30s', target: 0 },
];

// En modo stress cada nivel es su propio escenario: k6 etiqueta las métricas con su nombre y el resumen
// muestra el p(95) y los errores de cada nivel por separado, así se ve en cuál empieza a degradarse.
function buildStressScenarios() {
  const scenarios = {};
  STRESS_LEVELS.forEach((vus, index) => {
    scenarios[`nivel_${vus}`] = {
      executor: 'constant-vus',
      vus,
      duration: `${STRESS_LEVEL_DURATION_SECONDS}s`,
      startTime: `${index * (STRESS_LEVEL_DURATION_SECONDS + STRESS_GAP_SECONDS)}s`,
      gracefulStop: '5s',
    };
  });
  return scenarios;
}

function buildStressThresholds() {
  const thresholds = {};
  STRESS_LEVELS.forEach((vus) => {
    thresholds[`http_req_duration{scenario:nivel_${vus}}`] = ['p(95)<1000'];
    thresholds[`http_req_failed{scenario:nivel_${vus}}`] = ['rate<0.01'];
  });
  return thresholds;
}

function buildOptions() {
  if (MODE === 'smoke') {
    return { vus: 1, duration: '15s', thresholds: { checks: ['rate>0.99'] } };
  }
  if (MODE === 'stress') {
    return { scenarios: buildStressScenarios(), thresholds: buildStressThresholds() };
  }
  return {
    stages: LOAD_STAGES,
    thresholds: {
      http_req_failed: ['rate<0.01'],
      http_req_duration: ['p(95)<1000'],
      checks: ['rate>0.99'],
    },
  };
}

export const options = buildOptions();

// Se ejecuta UNA vez. El login está limitado a 5 intentos por minuto por IP
// (app.rate-limit.limits.login), así que no puede hacerse en cada iteración.
export function setup() {
  if (!EMAIL || !PASSWORD) {
    fail('Escribe tu correo y contraseña en las constantes EMAIL y PASSWORD del script.');
  }

  const response = http.post(
    `${BASE_URL}/users/auth/login`,
    JSON.stringify({ email: EMAIL, password: PASSWORD, clientType: 'ADMIN_PANEL' }),
    { headers: { 'Content-Type': 'application/json' } },
  );

  if (response.status !== 200) {
    fail(`Login fallido (${response.status}): ${response.body}`);
  }

  return { token: response.json('data.token') };
}

function buildHeaders(token) {
  return { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' };
}

function readScreens(headers) {
  for (const endpoint of READ_ENDPOINTS) {
    group(endpoint.name, () => {
      const response = http.get(`${BASE_URL}${endpoint.path}`, {
        headers,
        tags: { endpoint: endpoint.name },
      });

      check(response, {
        'HTTP 200': (r) => r.status === 200,
        'success=true': (r) => r.status === 200 && r.json('success') === true,
      });

      sleep(1);
    });
  }
}

// Crea un equipo y lo borra (borrado lógico: libera el nombre, pero la fila queda en la base).
function createAndDeleteTeam(headers) {
  group('Escritura: crear y borrar equipo', () => {
    const name = `${TEST_DATA_PREFIX}${__VU}-${__ITER}-${Date.now()}`;

    const created = http.post(`${BASE_URL}/teams`, JSON.stringify({ name }), {
      headers,
      tags: { endpoint: 'POST /teams' },
    });
    const wasCreated = check(created, {
      'crear equipo: 200/201': (r) => r.status === 200 || r.status === 201,
    });
    if (!wasCreated) {
      return;
    }

    const teamId = created.json('data.id');
    const deleted = http.del(`${BASE_URL}/teams/${teamId}`, null, {
      headers,
      tags: { endpoint: 'DELETE /teams' },
    });
    check(deleted, { 'borrar equipo: 200/204': (r) => r.status === 200 || r.status === 204 });

    sleep(1);
  });
}

export default function (data) {
  const headers = buildHeaders(data.token);
  readScreens(headers);
  if (WITH_WRITES) {
    createAndDeleteTeam(headers);
  }
}
