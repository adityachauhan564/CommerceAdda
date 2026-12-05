import http from "k6/http";
import { check } from "k6";

const BASE_URL = __ENV.BASE_URL || "http://localhost:8080";

export const options = {
  vus: 5,
  iterations: 30,
};

export default function () {
  const res = http.post(
    `${BASE_URL}/api/v1/auth/login`,
    JSON.stringify({ email: "rate-probe@commerceadda.dev", password: "InvalidPassword1!" }),
    {
      headers: {
        "Content-Type": "application/json",
        "X-Forwarded-For": "198.51.100.42",
      },
    }
  );

  check(res, {
    "status is auth failure or rate limited 429": (r) =>
      r.status === 401 || r.status === 400 || r.status === 429,
  });
}
