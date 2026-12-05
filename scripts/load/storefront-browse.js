import http from "k6/http";
import { check, sleep } from "k6";

const BASE_URL = __ENV.BASE_URL || "http://localhost:8080";

export const options = {
  stages: [
    { duration: "15s", target: 10 },
    { duration: "30s", target: 30 },
    { duration: "15s", target: 0 },
  ],
  thresholds: {
    http_req_failed: ["rate<0.01"],
    http_req_duration: ["p(95)<500"],
  },
};

export default function () {
  const categoriesRes = http.get(`${BASE_URL}/api/v1/categories`, {
    tags: { endpoint: "categories" },
  });
  check(categoriesRes, {
    "categories 200": (r) => r.status === 200,
  });

  const catalogRes = http.get(`${BASE_URL}/api/v1/products?page=0&size=12&sort=price,asc`, {
    tags: { endpoint: "products_list" },
  });
  check(catalogRes, {
    "catalog 200": (r) => r.status === 200,
  });

  const detailRes = http.get(`${BASE_URL}/api/v1/products/slug/commerceadda-pro-anc-headphones`, {
    tags: { endpoint: "product_detail" },
  });
  check(detailRes, {
    "detail 200": (r) => r.status === 200,
  });

  sleep(0.5);
}
