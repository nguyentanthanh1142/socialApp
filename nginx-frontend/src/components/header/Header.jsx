// src/components/header/Header.jsx
import React, { useState, useEffect, useCallback } from "react";
import Box from "@mui/material/Box";
import IconButton from "@mui/material/IconButton";
import Badge from "@mui/material/Badge";
import AccountCircle from "@mui/icons-material/AccountCircle";
import Avatar from "@mui/material/Avatar";
import MailIcon from "@mui/icons-material/Mail";
import NotificationsIcon from "@mui/icons-material/Notifications";
import MoreIcon from "@mui/icons-material/MoreVert";
import LightModeIcon from "@mui/icons-material/LightMode";
import DarkModeIcon from "@mui/icons-material/DarkMode";
import Tooltip from "@mui/material/Tooltip";

import NotificationMenu from "@/features/notifications/components/NotificationMenu";
import MessageMenu from "@/features/chat/components/MessageMenu";
import SearchBar from "./SearchBar";
import ProfileMenu from "./ProfileMenu";
import MobileMenu from "./MobileMenu";
import { useUser } from "@/providers/UserProvider";
import { useColorMode } from "@/context/ColorModeContext";
import { isAuthenticated } from "@/features/auth/services/authenticationService";
import { getAvatarUrl } from "@/utils/avatarUtils";
import { getUnreadNotificationCount, readAllNotification } from "@/features/notifications/services/notificationService"; // <-- Import service lấy số lượng chưa đọc

export default function Header() {
  const [profileAnchor, setProfileAnchor] = React.useState(null);
  const [mobileMoreAnchorEl, setMobileMoreAnchorEl] = React.useState(null);
  const [notificationAnchorEl, setNotificationAnchorEl] = React.useState(null);
  const [messageAnchorEl, setMessageAnchorEl] = React.useState(null);

  const [unreadCount, setUnreadCount] = useState(0);

  const { currentUser } = useUser();
  const { mode, toggleColorMode } = useColorMode();

  const fetchUnreadCount = useCallback(async () => {
    if (!isAuthenticated()) return 0;
    const res = await getUnreadNotificationCount();
    return res?.data?.result || 0;
  }, []);

  useEffect(() => {
    let cancelled = false;

    const loadUnreadCount = async () => {
      try {
        const count = await fetchUnreadCount();
        if (!cancelled) {
          setUnreadCount(count);
        }
      } catch (err) {
        console.error("Failed to load unread notification count", err);
      }
    };

    loadUnreadCount();

    return () => {
      cancelled = true;
    };
  }, [fetchUnreadCount]);

  const handleNotificationOpen = useCallback(
    async (event) => {
      setNotificationAnchorEl(event.currentTarget);

      if (unreadCount > 0) {
        try {
          await readAllNotification();
          setUnreadCount(0);
        } catch (err) {
          console.error("Failed to mark notifications as read", err);
        }
      }
    },
    [unreadCount]
  );

  const handleNotificationClose = useCallback(() => {
    setNotificationAnchorEl(null);
    setUnreadCount(0);
  }, []);

  const handleMessageOpen = useCallback((event) => {
    setMessageAnchorEl(event.currentTarget);
  }, []);

  const handleMessageClose = useCallback(() => {
    setMessageAnchorEl(null);
  }, []);

  const handleProfileMenuOpen = useCallback((event) => {
    setProfileAnchor(event.currentTarget);
  }, []);

  const handleProfileMenuClose = useCallback(() => {
    setProfileAnchor(null);
  }, []);

  const handleMobileMenuOpen = useCallback((event) => {
    setMobileMoreAnchorEl(event.currentTarget);
  }, []);

  const handleMobileMenuClose = useCallback(() => {
    setMobileMoreAnchorEl(null);
  }, []);

  return (
    <Box sx={{ flexGrow: 1, display: "flex", alignItems: "center" }}>
      <IconButton size="large" edge="start" color="inherit" aria-label="logo" sx={{ mr: 1 }}>
        <Box
          component="img"
          sx={{ width: 35, height: 35, borderRadius: 1 }}
          src="/logo/social-logo.png"
          alt="logo"
        />
      </IconButton>
      <SearchBar />
      <Box sx={{ flexGrow: 1 }} />

      <Box sx={{ display: { xs: "none", md: "flex" }, alignItems: "center" }}>
        <Tooltip title={mode === "dark" ? "Switch to Light Mode" : "Switch to Dark Mode"}>
          <IconButton
            id="header-theme-toggle"
            size="large"
            aria-label="toggle colour mode"
            color="inherit"
            onClick={toggleColorMode}
          >
            {mode === "dark" ? (
              <LightModeIcon sx={{ color: "#f5a623" }} />
            ) : (
              <DarkModeIcon sx={{ color: "#7986cb" }} />
            )}
          </IconButton>
        </Tooltip>

        <IconButton size="large" aria-label="messages" color="inherit" onClick={handleMessageOpen}>
          <Badge color="error">
            <MailIcon />
          </Badge>
        </IconButton>

        <IconButton
          size="large"
          aria-label="notifications"
          color="inherit"
          onClick={handleNotificationOpen}
        >
          <Badge badgeContent={unreadCount} color="error">
            <NotificationsIcon />
          </Badge>
        </IconButton>

        <IconButton
          size="small"
          edge="end"
          aria-label="account"
          aria-haspopup="true"
          onClick={handleProfileMenuOpen}
          color="inherit"
          sx={{ ml: 1 }}
        >
          {currentUser?.avatarUrl || currentUser?.gender ? (
            <Avatar
              src={getAvatarUrl(currentUser.avatarUrl, currentUser.gender)}
              alt={currentUser.name}
              sx={{ width: 34, height: 34 }}
            />
          ) : currentUser?.name ? (
            <Avatar sx={{ width: 34, height: 34, fontSize: 14 }}>
            </Avatar>
          ) : (
            <AccountCircle sx={{ fontSize: 32 }} />
          )}
        </IconButton>
      </Box>

      <Box sx={{ display: { xs: "flex", md: "none" } }}>
        <IconButton
          size="large"
          aria-label="more"
          aria-haspopup="true"
          onClick={handleMobileMenuOpen}
          color="inherit"
        >
          <MoreIcon />
        </IconButton>
      </Box>

      <MobileMenu
        anchorEl={mobileMoreAnchorEl}
        open={Boolean(mobileMoreAnchorEl)}
        onClose={handleMobileMenuClose}
        onOpenProfile={handleProfileMenuOpen}
        onOpenNotification={handleNotificationOpen}
      />
      <ProfileMenu
        anchorEl={profileAnchor}
        open={Boolean(profileAnchor)}
        onClose={handleProfileMenuClose}
      />
      <NotificationMenu
        anchorEl={notificationAnchorEl}
        open={Boolean(notificationAnchorEl)}
        onClose={handleNotificationClose}
      />
      <MessageMenu
        anchorEl={messageAnchorEl}
        open={Boolean(messageAnchorEl)}
        onClose={handleMessageClose}
      />
    </Box>
  );
}