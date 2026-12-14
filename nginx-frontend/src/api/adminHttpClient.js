import axios from "axios";
import { CONFIG } from "../configurations/configuration";

function getCookieValue(name) {
  if (typeof document === "undefined" || !document.cookie) return null;
  const cookies = document.cookie.split("; ");
  for (const cookie of cookies) {
    const eqIndex = cookie.indexOf("=");
    if (eqIndex === -1) continue;
    const key = cookie.slice(0, eqIndex);
    if (key === name) {
      return decodeURIComponent(cookie.slice(eqIndex + 1));
    }
  }
  return null;
}

export const adminHttpClient = axios.create({
  baseURL: CONFIG.API_GATEWAY,
  timeout: 30_000,
  withCredentials: true,
  xsrfCookieName: "XSRF-TOKEN",
  xsrfHeaderName: "X-XSRF-TOKEN",
  headers: {
    "Content-Type": "application/json",
  },
});

adminHttpClient.interceptors.request.use(
  (config) => {
    const method = (config.method || "").toUpperCase();
    const isMutating = ["POST", "PUT", "PATCH", "DELETE"].includes(method);
    const url = config.url || "";
    const isAdminLogin = url.endsWith("/admin/auth/login") || url.includes("/admin/auth/login?");

    if (isMutating && !isAdminLogin) {
      const xsrfToken = getCookieValue("XSRF-TOKEN");
      if (xsrfToken) {
        config.headers = config.headers || {};
        config.headers["X-XSRF-TOKEN"] = xsrfToken;
      }
    }
    return config;
  },
  (error) => Promise.reject(error)
);

adminHttpClient.interceptors.response.use(
  (response) => {
    const requestUrl = response?.config?.url || "";
    console.log(`[adminHttpClient] SUCCESS ${requestUrl} → ${response.status}`);
    return response;
  },

  (error) => {
    const status = error?.response?.status;
    const requestUrl = error?.config?.url || "";
    console.log(`[adminHttpClient] ERROR ${requestUrl} → ${status}`);
    console.log(error);
    if (
      status === 401 &&
      window.location.pathname.startsWith("/admin") &&
      window.location.pathname !== "/admin/login"
    ) {
      window.location.replace("/admin/login");
    }
    return Promise.reject(error);
  }
);

export default adminHttpClient;