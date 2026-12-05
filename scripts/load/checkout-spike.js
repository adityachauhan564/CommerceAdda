import http from "k6/http";
import { check, sleep } from "k6";
import { uuidv4 } from "https://jslib.k6.io/k6-utils/1.4.0/index.js";

const BASE_URL = __ENV.BASE_URL || "http://localhost:8080";
const ACCESS_TOKEN = __ENV.ACCESS_TOKEN || "";
const ADDRESS_ID = __ENV.ADDRESS_ID || "";

export const options = {
  scenarios: {
    checkout_spike: {
      executor: "ramping-arrival-rate",
      startRate: 2,
      timeUnit: "1s",
      preAllocatedVUs: 15,
      maxVUs: 40,
      stages: [
        { duration: "10s", target: 5 },
        { duration: "20s", target: 15 },
        { duration: "10s", target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_duration: ["p(95)<1500"],
  },
};

export default function () {
  if (!ACCESS_TOKEN || !ADDRESS_ID) {
    throw new Error("Set ACCESS_TOKEN and ADDRESS_ID env vars to run checkout-spike.js");
  }

  const headers = {
    Authorization: `Bearer ${ACCESS_TOKEN}`,
    "Content-Type": "application/json",
    "Idempotency-Key": uuidv4(),
  };

  const payload = JSON.stringify({
    shippingAddressId: ADDRESS_ID,
    paymentMethod: "CARD",
  });

  const res = http.post(`${BASE_URL}/api/v1/orders`, payload, { headers });
  check(res, {
    "accepted, conflict, or rate-limited": (r) =>
      r.status === 202 || r.status === 201 || r.status === 409 || r.status === 429,
  });

  sleep(0.5);
}
