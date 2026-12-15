import React, { useContext, useMemo } from "react";
import RefreshIcon from "@mui/icons-material/Refresh";
import Divider from "@mui/material/Divider";
import List from "@mui/material/List";
import { Box, Typography, IconButton, CircularProgress, Alert } from "@mui/material";
import ContactsOutlinedIcon from "@mui/icons-material/ContactsOutlined";
import EmptyState from "./EmptyState";

import ChatBox from "./ChatBox";
import MinimizedChatList from "./MinimizedChatList";
import { FriendListItem } from "./FriendListItem";
import { useFriendChat } from "../features/chat/hooks/useFriendChat";
import { PresenceProvider } from "../providers/PresenceProvider";
import { AuthContext } from "../context/AuthContext";
import { getCurrentUserId } from "../features/auth/services/authenticationService";

export default function FriendList() {
  const {
    contacts,
    loading,
    error,
    loadingMore,
    lastElementRef,
    openedChats,
    minimizedChats,
    loadConversations,
    openChatBox,
    closeChatBox,
    handleMinimize,
    handleRestoreChat,
  } = useFriendChat();

  const authContext = useContext(AuthContext);
  const authUserId = authContext?.userId;
  const currentUserId = useMemo(
    () => authUserId || getCurrentUserId(),
    [authUserId]
  );

  const userIds = useMemo(() => {
    if (!contacts) return [];
    return contacts
      .map((contact) => {
        const target = contact.participants?.find(
          (participant) => String(participant.userId) !== String(currentUserId)
        );
        return target?.userId || contact.userId || contact.friendId || null;
      })
      .filter(Boolean);
  }, [contacts, currentUserId]);

  return (
    <PresenceProvider userIds={userIds}>
      <Box sx={{ pt: 2, pb: 1, width: "100%" }}>
        <Box sx={{ px: 2, pb: 1, display: "flex", alignItems: "center", justifyContent: "space-between" }}>
          <Typography
            sx={{
              fontWeight: 700,
              color: "text.secondary",
              letterSpacing: 0.5,
              textTransform: "uppercase",
              fontSize: "0.8rem",
            }}
          >
            Contacts
          </Typography>
        </Box>

        {loading ? (
          <Box sx={{ display: "flex", justifyContent: "center", p: 3 }}>
            <CircularProgress size={28} />
          </Box>
        ) : error ? (
          <Box sx={{ p: 2 }}>
            <Alert
              severity="error"
              action={
                <IconButton onClick={loadConversations} aria-label="retry">
                  <RefreshIcon />
                </IconButton>
              }
            >
              {error}
            </Alert>
          </Box>
        ) : !contacts || contacts.length === 0 ? (
          <EmptyState
            icon={ContactsOutlinedIcon}
            title="No contacts yet"
            description="Add friends to see them here and start conversations anytime."
            primaryLabel="Add friend"
            primaryTo="/friends?tab=suggestions"
            secondaryLabel="Search people"
            secondaryTo="/friends?tab=suggestions"
          />
        ) : (
          <List sx={{ width: "100%", p: 0 }}>
            {contacts.map((contact, index) => {
              const isLast = index === contacts.length - 1;
              return (
                <FriendListItem
                  key={contact.id}
                  conversation={contact}
                  onClick={() => openChatBox(contact)}
                  lastElementRef={isLast ? lastElementRef : null}
                />
              );
            })}

            {loadingMore && (
              <Box sx={{ display: "flex", justifyContent: "center", p: 2 }}>
                <CircularProgress size={20} />
              </Box>
            )}
          </List>
        )}
      </Box>

      {/* Khung chat đang mở: sát đáy (bottom: 0), chừa chỗ bên phải cho minimize stack */}
      {openedChats.map((chat, index) => {
        const hasMinimized = minimizedChats && minimizedChats.length > 0;
        const baseRight = hasMinimized ? 80 : 20;
        const chatWidth = 320;
        const chatGap = 16;
        return (
          <Box
            key={chat.id}
            sx={{
              position: "fixed",
              bottom: 0,
              right: {
                xs: 8,
                sm: baseRight + index * (chatWidth + chatGap),
              },
              width: {
                xs: "calc(100vw - 16px)",
                sm: chatWidth,
              },
              maxWidth: 340,
              zIndex: 1300,
              transition: "right 0.25s cubic-bezier(0.4, 0, 0.2, 1), bottom 0.25s ease",
            }}
          >
            <ChatBox
              conversation={chat}
              onClose={() => closeChatBox(chat.id)}
              onMinimize={() => handleMinimize(chat)}
            />
          </Box>
        );
      })}

      <MinimizedChatList
        minimizedChats={minimizedChats}
        onRestore={handleRestoreChat}
        onClose={(id) => closeChatBox(id)}
      />
    </PresenceProvider>
  );
}
