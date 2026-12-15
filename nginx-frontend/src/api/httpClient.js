import axios from "axios";
import { CONFIG } from "../configurations/configuration";
import { getToken, removeToken, isTokenValid } from "../storage/localStorageService";
import { disconnectSocket } from "../services/socketService";

const httpClient = axios.create({
  baseURL: CONFIG.API_GATEWAY,
  timeout: 5000,
  headers: {
    "Content-Type": "application/json",
  },
});

httpClient.interceptors.request.use(
  (config) => {
    const token = getToken();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

httpClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error?.response?.status;
    const requestUrl = error?.config?.url || "";
    const isAuthEndpoint =
      requestUrl.includes("/identity/auth/token") ||
      requestUrl.includes("/identity/auth/outbound");

    const isSessionVerification = requestUrl.includes("/identity/auth/check-auth");
    const isGatewayUnauth = error?.response?.data?.code === 1401;
    const tokenInvalid = !isTokenValid();

    if (status === 401 && !isAuthEndpoint && (isSessionVerification || isGatewayUnauth || tokenInvalid)) {
      disconnectSocket();
      removeToken();
      if (window.location.pathname !== "/login") {
        window.location.replace("/login");
      }
    }

    return Promise.reject(error);
  }
);

export const axiosPublicClient = axios.create({
  baseURL: CONFIG.API_GATEWAY,
  timeout: 5000,
  headers: {
    "Content-Type": "application/json",
  },
});

export default httpClient;
