import React, {
  createContext,
  useContext,
  useEffect,
  useMemo,
  useState,
} from "react";
import { useSocket } from "./SocketProvider";
import { getPresencesBatch } from "../services/presenceService";

const PresenceContext = createContext({});

export const PresenceProvider = ({ children, userIds = [] }) => {
  const { subscribe } = useSocket();
  const [presences, setPresences] = useState({});

  const userIdsKey = useMemo(() => {
    return Array.from(new Set((userIds || []).filter(Boolean)))
      .sort()
      .join(",");
  }, [userIds]);

  useEffect(() => {
    if (!userIdsKey) return undefined;

    let cancelled = false;
    const idsToFetch = userIdsKey.split(",");

    const fetchInitialPresences = async () => {
      try {
        const response = await getPresencesBatch(idsToFetch);
        const resData = response?.data || response;
        const actualData = resData?.result || resData;

        if (!cancelled && actualData) {
          setPresences((prev) => ({ ...prev, ...actualData }));
        }
      } catch (error) {
        console.error("Failed to load presence batch:", error);
      }
    };

    fetchInitialPresences();
    return () => {
      cancelled = true;
    };
  }, [userIdsKey]);

  useEffect(() => {
    if (!subscribe) return undefined;

    const unsubscribe = subscribe("user_presence_changed", (data) => {
      if (!data?.userId) return;
      setPresences((prev) => {
        const current = prev[data.userId];
        if (
          current &&
          current.status === data.status &&
          current.lastSeen === data.lastSeen
        ) {
          return prev;
        }
        return {
          ...prev,
          [data.userId]: {
            status: data.status,
            lastSeen: data.lastSeen,
          },
        };
      });
    });

    return () => {
      if (typeof unsubscribe === "function") unsubscribe();
    };
  }, [subscribe]);

  return (
    <PresenceContext.Provider value={presences}>
      {children}
    </PresenceContext.Provider>
  );
};

export const usePresence = (userId) => {
  const presences = useContext(PresenceContext) || {};
  if (!userId) {
    return { status: "OFFLINE", lastSeen: null };
  }
  return (
    presences[userId] ||
    presences[String(userId)] || { status: "OFFLINE", lastSeen: null }
  );
};
