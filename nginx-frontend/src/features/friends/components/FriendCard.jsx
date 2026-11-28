import React, { useState, useRef } from "react";
import {
  Card,
  Avatar,
  Typography,
  Box,
  Button,
  Link,
  Popover,
} from "@mui/material";
import ChatIcon from "@mui/icons-material/Chat";
import { Link as RouterLink, useNavigate } from "react-router-dom";
import { formatRelativeTime } from "@/utils/dateUtils";
import { useChat } from "@/providers/ChatProvider";
import RelationActionButtons from "./RelationActionButtons";
import AuthorHoverCard from "./AuthorHoverCard";
import { getUserAvatarUrl } from "@/utils/avatarUtils"; // Bạn chỉnh lại đúng đường dẫn file utils của dự án nhé

export default function FriendCard({
  relation,
  currentUserId,
  onUnfriend,
  onBlock,
}) {
  const navigate = useNavigate();
  const [anchorEl, setAnchorEl] = useState(null);
  const { startConversation = () => { } } = useChat();

  const timeoutRef = useRef(null);

  if (!relation) return null;

  const otherParticipant =
    relation.participants?.find((p) => p.userId !== currentUserId) ||
    relation.participants?.[0] ||
    relation.targetUser ||
    {};

  const rawFullName = [
    otherParticipant.firstName || otherParticipant.firstname,
    otherParticipant.lastName || otherParticipant.lastname,
  ]
    .map((s) => (s ? String(s).trim() : ""))
    .filter(Boolean)
    .join(" ")
    .trim();

  const username = (otherParticipant.username || "").trim();

  const displayName =
    (relation.conversationName && relation.conversationName.trim()) ||
    rawFullName ||
    (otherParticipant.name && otherParticipant.name.trim()) ||
    username ||
    "Friend";

  const showUsernameSubtitle = Boolean(
    username && rawFullName && displayName.toLowerCase() !== username.toLowerCase()
  );

  const avatarSrc =
    relation.conversationAvatar ||
    getUserAvatarUrl(otherParticipant);

  const targetUserId =
    otherParticipant.userId || relation.participantsHash || relation.id;

  const handleOpenChat = async () => {
    try {
      if (otherParticipant.userId) {
        await startConversation(otherParticipant.userId);
        navigate("/chat");
      }
    } catch (err) {
      console.error("Failed to start conversation:", err);
    }
  };

  const handleProfileClick = () => {
    if (otherParticipant.username || otherParticipant.userId) {
      navigate(`/u/${otherParticipant.username || otherParticipant.userId}`);
    }
  };

  const handleMouseEnter = (event) => {
    const currentTarget = event.currentTarget;
    if (timeoutRef.current) clearTimeout(timeoutRef.current);

    timeoutRef.current = setTimeout(() => {
      setAnchorEl(currentTarget);
    }, 350);
  };

  const handleMouseLeave = () => {
    if (timeoutRef.current) clearTimeout(timeoutRef.current);

    timeoutRef.current = setTimeout(() => {
      setAnchorEl(null);
    }, 200);
  };

  const handleCardMouseEnter = () => {
    if (timeoutRef.current) clearTimeout(timeoutRef.current);
  };

  return (
    <Card
      sx={{
        p: 2,
        borderRadius: 3,
        border: "1px solid",
        borderColor: "divider",
        bgcolor: "background.paper",
        boxShadow: "0 1px 3px rgba(0,0,0,0.05)",
        display: "flex",
        flexDirection: "row",
        alignItems: "center",
        justifyContent: "space-between",
        gap: 2,
        width: "100%",
        height: 104,
        minHeight: 104,
        maxHeight: 104,
        boxSizing: "border-box",
        transition: "all 0.2s ease",
        "&:hover": {
          boxShadow: "0 4px 16px rgba(0,0,0,0.08)",
          borderColor: "divider",
        },
      }}
    >
      <Box sx={{ display: "flex", alignItems: "center", gap: 2, minWidth: 0, flex: 1 }}>
        <Avatar
          src={avatarSrc}
          alt={displayName}
          onClick={handleProfileClick}
          sx={{
            width: 54,
            height: 54,
            flexShrink: 0,
            cursor: "pointer",
            boxShadow: "0 2px 8px rgba(0,0,0,0.08)",
            transition: "opacity 0.2s",
            "&:hover": { opacity: 0.85 },
          }}
        />

        <Box sx={{ minWidth: 0, flex: 1, display: "flex", flexDirection: "column", justifyContent: "center" }}>
          <Link
            component={RouterLink}
            to={`/u/${username || targetUserId}`}
            onMouseEnter={handleMouseEnter}
            onMouseLeave={handleMouseLeave}
            style={{ textDecoration: "none", color: "inherit", width: "fit-content" }}
          >
            <Typography
              variant="subtitle1"
              fontWeight={700}
              noWrap
              sx={{
                cursor: "pointer",
                lineHeight: 1.3,
                fontSize: "0.95rem",
                "&:hover": { textDecoration: "underline" },
              }}
            >
              {displayName}
            </Typography>
          </Link>

          {showUsernameSubtitle && (
            <Typography variant="caption" color="text.secondary" display="block" noWrap sx={{ lineHeight: 1.2 }}>
              @{username}
            </Typography>
          )}

          {relation.createdDate && (
            <Typography variant="caption" color="text.secondary" sx={{ mt: showUsernameSubtitle ? 0.25 : 0.4, display: "block", lineHeight: 1.2 }}>
              Friends since {formatRelativeTime(relation.createdDate)}
            </Typography>
          )}
        </Box>
      </Box>

      <Popover
        open={Boolean(anchorEl)}
        anchorEl={anchorEl}
        onClose={() => setAnchorEl(null)}
        anchorOrigin={{ vertical: "bottom", horizontal: "left" }}
        transformOrigin={{ vertical: "top", horizontal: "left" }}
        disableRestoreFocus
        disableScrollLock
        sx={{
          pointerEvents: "none",
        }}
        slotProps={{
          paper: {
            sx: { pointerEvents: "auto", mt: 0.5 },
            onMouseEnter: handleCardMouseEnter,
            onMouseLeave: handleMouseLeave,
          },
        }}
      >
        <AuthorHoverCard userId={targetUserId} />
      </Popover>

      <Box sx={{ display: "flex", alignItems: "center", gap: 1, alignSelf: "center", flexShrink: 0 }}>
        <Button
          variant="outlined"
          color="primary"
          size="small"
          startIcon={<ChatIcon />}
          onClick={handleOpenChat}
          sx={{
            borderRadius: 2,
            textTransform: "none",
            fontWeight: 600,
            px: 2,
            whiteSpace: "nowrap",
          }}
        >
          Message
        </Button>

        <RelationActionButtons
          targetUserId={targetUserId}
          targetUserName={displayName}
          availableActions={["UNFRIEND", "BLOCK"]}
          status="ACCEPTED"
          size="small"
          onActionSuccess={(action) => {
            if (action === "UNFRIEND") onUnfriend?.(targetUserId);
            if (action === "BLOCK") onBlock?.(targetUserId);
          }}
        />
      </Box>
    </Card>
  );
}