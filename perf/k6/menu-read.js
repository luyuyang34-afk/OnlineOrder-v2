// Menu read load test.  k6 run -e BASE_URL=http://localhost:8080 -e RPS=200 perf/k6/menu-read.js
import http from "k6/http";
import { check } from "k6";

const BASE_URL = __ENV.BASE_URL || "http://localhost:8080";
const RPS = Number(__ENV.RPS || 200);
const RESTAURANTS = Number(__ENV.RESTAURANTS || 3);

export const options = {
  scenarios: {
    menu: {
      executor: "constant-arrival-rate",
      rate: RPS,
      timeUnit: "1s",
      duration: __ENV.DURATION || "60s",
      preAllocatedVUs: 50,
      maxVUs: 400,
    },
  },
  thresholds: {
    http_req_failed: ["rate<0.01"],
    "http_req_duration{endpoint:menu}": ["p(95)<200"],
  },
  summaryTrendStats: ["avg", "med", "p(90)", "p(95)", "p(99)", "max"],
};

export default function () {
  const id = 1 + Math.floor(Math.random() * RESTAURANTS);
  const res = http.get(`${BASE_URL}/restaurant/${id}/menu`, { tags: { endpoint: "menu" } });
  check(res, { "status 200": (r) => r.status === 200 });
}
