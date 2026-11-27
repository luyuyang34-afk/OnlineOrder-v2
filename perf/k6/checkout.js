// Concurrent checkout load test: many users race for one dish with limited stock.
//   k6 run -e BASE_URL=http://localhost:8080 -e MENU_ITEM_ID=2 -e USERS=50 perf/k6/checkout.js
// Afterwards check in SQL that stock never went below 0 and units sold == initial stock.
import http from "k6/http";
import { check } from "k6";
import { Counter } from "k6/metrics";

const BASE_URL = __ENV.BASE_URL || "http://localhost:8080";
const MENU_ITEM_ID = Number(__ENV.MENU_ITEM_ID || 2);
const USERS = Number(__ENV.USERS || 50);
const placed = new Counter("orders_placed");
const rejected = new Counter("orders_rejected_out_of_stock");

export const options = {
  scenarios: {
    race: { executor: "per-vu-iterations", vus: USERS, iterations: 1, maxDuration: "2m" },
  },
};

const json = { headers: { "Content-Type": "application/json" } };

export default function () {
  const email = `k6-${__VU}-${Date.now()}@quickbite.test`;
  const password = "k6-load-test-pass";
  http.post(`${BASE_URL}/signup`, JSON.stringify({ email, password, first_name: "K6" }), json);
  http.post(`${BASE_URL}/login`, { username: email, password }); // cookie jar keeps JSESSIONID
  const add = http.post(`${BASE_URL}/cart`, JSON.stringify({ menu_id: MENU_ITEM_ID }), json);
  if (add.status !== 200) return; // already sold out at add time

  const key = `k6-${__VU}-${Date.now()}`;
  const res = http.post(`${BASE_URL}/cart/checkout`, null, { headers: { "Idempotency-Key": key } });
  // Retry with the SAME key, as a client would after a timeout: must not create a second order.
  const retry = http.post(`${BASE_URL}/cart/checkout`, null, { headers: { "Idempotency-Key": key } });
  if (res.status === 201) placed.add(1);
  if (res.status === 409) rejected.add(1);
  check(res, { "201 or 409": (r) => r.status === 201 || r.status === 409 });
  if (res.status === 201) {
    check(retry, { "retry returns same order": (r) => r.status === 200 && r.json("id") === res.json("id") });
  }
}
