import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import { useLocation } from "react-router-dom";
import {
  createSocket,
  disconnectSocket,
  isSocketBlockedPath,
} from "../services/socketService";
import { getDeviceId, getTabId } from "../services/deviceService";
import { getToken, isTokenValid } from "../storage/localStorageService";
import { AuthContext } from "../context/AuthContext";

const SocketContext = createContext(null);

export const SocketProvider = ({ children }) => {
  const { pathname } = useLocation();
  const authContext = useContext(AuthContext);
  const isAuth = Boolean(authContext?.isAuthenticated);
  const authLoading = Boolean(authContext?.loading);

  const isBlockedRoute = isSocketBlockedPath(pathname);
  const token = isAuth && !isBlockedRoute ? getToken() : null;
  const hasValidToken = Boolean(token && isTokenValid(token));
  const canConnect = !authLoading && !isBlockedRoute && isAuth && hasValidToken;

  const socketRef = useRef(null);
  const activeTokenRef = useRef(null);
  const isAuthRef = useRef(isAuth);
  const pathnameRef = useRef(pathname);
  const listeners = useRef({});
  const [socket, setSocket] = useState(null);
  const [connected, setConnected] = useState(false);

  isAuthRef.current = isAuth;
  pathnameRef.current = pathname;

  const dispatchEvent = useCallback((event, payload) => {
    const handlers = listeners.current[event];
    if (!handlers || handlers.length === 0) return;
    handlers.forEach((handler) => handler(payload));
  }, []);

  const teardownSocket = useCallback(() => {
    disconnectSocket();
    socketRef.current = null;
    activeTokenRef.current = null;
    setSocket(null);
    setConnected(false);
  }, []);

  const connectSocket = useCallback(
    ({ force = false } = {}) => {
      if (!isAuthRef.current || isSocketBlockedPath(pathnameRef.current)) {
        teardownSocket();
        return;
      }

      const currentToken = getToken();
      if (!currentToken || !isTokenValid(currentToken)) {
        teardownSocket();
        return;
      }

      if (!force && socketRef.current && activeTokenRef.current === currentToken) {
        if (!socketRef.current.connected && !socketRef.current.active) {
          socketRef.current.connect();
        }
        return;
      }

      disconnectSocket();

      const nextSocket = createSocket({
        token: currentToken,
        deviceId: getDeviceId(),
        tabId: getTabId(),
        pathname: pathnameRef.current,
      });

      if (!nextSocket) {
        socketRef.current = null;
        activeTokenRef.current = null;
        setSocket(null);
        setConnected(false);
        return;
      }

      socketRef.current = nextSocket;
      activeTokenRef.current = currentToken;
      setSocket(nextSocket);

      nextSocket.on("connect", () => {
        setConnected(true);
        dispatchEvent("connect");
      });
      nextSocket.on("disconnect", (reason) => {
        setConnected(false);
        dispatchEvent("disconnect", reason);
      });
      nextSocket.onAny((event, payload) => {
        dispatchEvent(event, payload);
      });

      nextSocket.connect();
    },
    [dispatchEvent, teardownSocket]
  );

  const reconnect = useCallback(() => {
    connectSocket({ force: true });
  }, [connectSocket]);

  useEffect(() => {
    if (!canConnect) {
      teardownSocket();
      return undefined;
    }

    connectSocket();
  }, [canConnect, token, connectSocket, teardownSocket]);

  const subscribe = useCallback((event, handler) => {
    if (!listeners.current[event]) {
      listeners.current[event] = [];
    }
    listeners.current[event].push(handler);

    return () => {
      listeners.current[event] = (listeners.current[event] || []).filter(
        (current) => current !== handler
      );
    };
  }, []);

  const unSubscribe = useCallback((event, handler) => {
    if (!listeners.current[event]) return;
    listeners.current[event] = listeners.current[event].filter(
      (current) => current !== handler
    );
  }, []);

  const emit = useCallback((event, data) => {
    if (socketRef.current && socketRef.current.connected) {
      socketRef.current.emit(event, data);
    } else {
      console.warn(`⚠️ [SOCKET] Cannot emit "${event}", socket is not connected!`);
    }
  }, []);

  const value = useMemo(
    () => ({
      socket,
      connected,
      subscribe,
      unSubscribe,
      unsubscribe: unSubscribe,
      reconnect,
      emit,
    }),
    [socket, connected, subscribe, unSubscribe, reconnect, emit]
  );

  return (
    <SocketContext.Provider value={value}>{children}</SocketContext.Provider>
  );
};

export const useSocket = () => {
  const context = useContext(SocketContext);
  if (!context) {
    throw new Error("useSocket must be used inside SocketProvider");
  }
  return context;
};