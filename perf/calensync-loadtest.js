import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  stages: [
    { duration: '10s', target: 20 },
    { duration: '30s', target: 100 },
    { duration: '10s', target: 0 },
  ],
  thresholds: {
    http_req_duration: ['p(95)<50', 'p(99)<100'],
    http_req_failed: ['rate<0.01'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

export default function () {
  const res = http.get(`${BASE_URL}/api/v1/calendars/TARGET2-EUR/days/2026-12-25`, {
    headers: { 'X-Tenant-Id': 'default' },
  });
  check(res, {
    'status is 200': (r) => r.status === 200,
    'etag present': (r) => Boolean(r.headers['Etag'] || r.headers['ETag']),
  });
  sleep(0.05);
}
