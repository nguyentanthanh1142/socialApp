import React, {
  createContext,
  useContext,
  useState,
  useEffect,
  useCallback,
  useMemo,
} from "react";
import { useLocation } from "react-router-dom";
import { getMyInfo } from "../features/profile/services/userService";
import { isAuthenticated, getCurrentUserId } from "../features/auth/services/authenticationService";
import { AuthContext } from "../context/AuthContext";
import { isSocketBlockedPath } from "../services/socketService";

const UserContext = createContext(null);

export const UserProvider = ({ children }) => {
  const { pathname } = useLocation();
  const authContext = useContext(AuthContext);
  const isAuth = Boolean(authContext?.isAuthenticated);
  const userId = authContext?.userId;
  const isBlockedRoute = isSocketBlockedPath(pathname);

  const [currentUser, setCurrentUser] = useState(null);
  const [loading, setLoading] = useState(true);

  const fetchCurrentUser = useCallback(async () => {
    if (!isAuthenticated()) {
      setCurrentUser(null);
      setLoading(false);
      return;
    }

    try {
      setLoading(true);
      const response = await getMyInfo();
      const rawUser = response?.data?.result || response?.result || response?.data;
      if (rawUser) {
        const displayName =
          [rawUser.firstName, rawUser.lastName].filter(Boolean).join(" ").trim() ||
          rawUser.username ||
          "User";
        const avatarUrl = rawUser.avatar || rawUser.avatarUrl || "";

        setCurrentUser({
          ...rawUser,
          id: rawUser.id || getCurrentUserId(),
          userId: rawUser.id || rawUser.userId || getCurrentUserId(),
          name: displayName,
          displayName,
          avatar: avatarUrl,
          avatarUrl,
        });
      }
    } catch (error) {
      console.warn("Failed to fetch current user profile:", error);
      const fallbackId = getCurrentUserId();
      if (fallbackId) {
        setCurrentUser((prev) => prev || { id: fallbackId, userId: fallbackId, name: "User", avatar: "" });
      }
    } finally {
      setLoading(false);
    }
  }, []);

  const canLoadUser = !isBlockedRoute && (isAuth || isAuthenticated());

  useEffect(() => {
    if (canLoadUser) {
      fetchCurrentUser();
    } else if (!isAuth && !isAuthenticated()) {
      setCurrentUser(null);
      setLoading(false);
    } else {
      setLoading(false);
    }
  }, [canLoadUser, isAuth, userId, fetchCurrentUser]);

  const value = useMemo(
    () => ({
      currentUser,
      setCurrentUser,
      loading,
      refreshUser: fetchCurrentUser,
    }),
    [currentUser, loading, fetchCurrentUser]
  );

  return (
    <UserContext.Provider value={value}>
      {children}
    </UserContext.Provider>
  );
};

export const useUser = () => {
  const context = useContext(UserContext);
  if (!context) {
    throw new Error("useUser must be used within a UserProvider");
  }
  return context;
};

export default UserContext;
