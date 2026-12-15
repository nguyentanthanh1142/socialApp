import { useContext, useMemo } from "react";
import { AuthContext } from "@/context/AuthContext";
import { usePresence } from "@/providers/PresenceProvider";
import { getCurrentUserId } from "@/features/auth/services/authenticationService";

export const useFriendPresence = (conversation) => {
  const authContext = useContext(AuthContext);
  const authUserId = authContext?.userId;
  const currentUserId = useMemo(
    () => authUserId || getCurrentUserId(),
    [authUserId]
  );

  const targetParticipant = conversation?.participants?.find((participant) => {
    return String(participant.userId) !== String(currentUserId);
  });

  const targetUserId =
    targetParticipant?.userId ||
    conversation?.userId ||
    conversation?.friendId ||
    null;

  const { status, lastSeen } = usePresence(targetUserId);

  return {
    targetUserId,
    status,
    lastSeen,
    isOnline: String(status).toUpperCase() === "ONLINE",
  };
};
