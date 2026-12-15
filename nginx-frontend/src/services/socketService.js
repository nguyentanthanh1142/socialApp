import { io } from "socket.io-client";
import { CONFIG } from "../configurations/configuration";
import { getToken, isTokenValid } from "../storage/localStorageService";
import { getDeviceId, getTabId } from "./deviceService";

let socketInstance = null;

const BLOCKED_SOCKET_PATHS = [
  "/admin",
  "/login",
  "/register",
  "/authenticated",
  "/verify-email-sent",
];

export const isSocketBlockedPath = (
  pathname = typeof window !== "undefined" ? window.location.pathname : ""
) => {
  if (!pathname) return false;
  return BLOCKED_SOCKET_PATHS.some(
    (prefix) => pathname === prefix || pathname.startsWith(`${prefix}/`)
  );
};

const resolveSocketUrl = () => {
  const fromRuntime = window._env_?.REACT_APP_SOCKET_URL;
  if (fromRuntime && fromRuntime.trim() && !fromRuntime.startsWith("$")) {
    return fromRuntime;
  }
  if (CONFIG.SOCKET_URL && !String(CONFIG.SOCKET_URL).startsWith("$")) {
    return CONFIG.SOCKET_URL;
  }
  return window.location.origin;
};

export const disconnectSocket = () => {
  if (!socketInstance) return;

  socketInstance.removeAllListeners();
  socketInstance.disconnect();
  socketInstance = null;
};

export const createSocket = ({ token, deviceId, tabId, pathname } = {}) => {
  if (isSocketBlockedPath(pathname)) {
    disconnectSocket();
    return null;
  }

  const authToken = token || getToken();

  if (!authToken || !isTokenValid(authToken)) {
    disconnectSocket();
    return null;
  }

  disconnectSocket();

  const socketUrl = resolveSocketUrl();
  const resolvedDeviceId = deviceId || getDeviceId();
  const resolvedTabId = tabId || getTabId();

  socketInstance = io(socketUrl, {
    autoConnect: false,
    transports: ["polling", "websocket"],
    auth: {
      token: authToken,
    },
    extraHeaders: {
      Authorization: `Bearer ${authToken}`,
      "X-Device-Id": resolvedDeviceId,
      "X-Tab-Id": resolvedTabId,
    },
    query: {
      deviceId: resolvedDeviceId,
      tabId: resolvedTabId,
    },
  });

  socketInstance.on("connect", () => {
    console.log("[SOCKET] Connected successfully! ID:", socketInstance?.id);
  });

  socketInstance.on("connect_error", (err) => {
    console.error("[SOCKET] Connection Error:", err.message);
  });

  return socketInstance;
};

export const getSocket = () => socketInstance;

export const reconnectSocket = (token) => {
  disconnectSocket();
  const nextSocket = createSocket({ token });
  if (nextSocket) {
    nextSocket.connect();
  }
  return nextSocket;
};