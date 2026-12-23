import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8083';
const AUTH_TOKEN = __ENV.AUTH_TOKEN || ''; // Optional: pass a JWT if you want to test authenticated routes

export const options = {
  stages: [
    { duration: '20s', target: 5 },   // Smoke test: 5 virtual users
    { duration: '40s', target: 50 },  // Ramp up to 50 concurrent users
    { duration: '60s', target: 100 }, // Hold at 100 concurrent users
    { duration: '20s', target: 0 },   // Ramp down
  ],
  thresholds: {
    http_req_duration: ['p(95)<300'], // 95% of read requests under 300ms
    http_req_failed: ['rate<0.01'],   // Less than 1% error rate
  },
};

export default function () {
  const headers = AUTH_TOKEN
    ? { Authorization: `Bearer ${AUTH_TOKEN}` }
    : {};

  // 1. Health check (baseline latency, no DB)
  const healthRes = http.get(`${BASE_URL}/api/health`);
  check(healthRes, {
    'health status is 200': (r) => r.status === 200,
  });

  // 2. Community feed (tests MongoDB compound index + pagination)
  const feedRes = http.get(`${BASE_URL}/api/community/feed?page=0`, { headers });
  check(feedRes, {
    'feed status is 200': (r) => r.status === 200,
    'feed p95 friendly': (r) => r.timings.duration < 500,
  });

  // 3. Trending posts (tests score_created_idx)
  const trendingRes = http.get(`${BASE_URL}/api/community/trending?page=0`, { headers });
  check(trendingRes, {
    'trending status is 200': (r) => r.status === 200,
  });

  sleep(1); // Simulate realistic user think time
}