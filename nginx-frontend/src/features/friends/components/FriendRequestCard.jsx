import React, { useState, useRef } from "react";
import {
  Card,
  CardMedia,
  Typography,
  Box,
  Tooltip,
  Popover,
} from "@mui/material";
import PeopleAltOutlinedIcon from "@mui/icons-material/PeopleAltOutlined";
import { useNavigate } from "react-router-dom";
import RelationActionButtons from "./RelationActionButtons";
import AuthorHoverCard from "./AuthorHoverCard";
import { getAvatarUrl } from "@/utils/avatarUtils"; // Chỉnh lại đường dẫn tương đối cho đúng với thư mục của bạn

/**
 * Friend Request Card for incoming/outgoing friend requests
 * @param {Object} props
 * @param {Object} props.req - Request object adhering to RelationResponse / friend request
 * @param {Function} [props.onConfirm] - Callback on request accept
 * @param {Function} [props.onDelete] - Callback on request reject / cancel
 */
export default function FriendRequestCard({ req, onConfirm, onDelete }) {
  const navigate = useNavigate();
  const [anchorEl, setAnchorEl] = useState(null);
  const timeoutRef = useRef(null);

  if (!req) return null;

  const targetId = req.targetUserId || req.userId || req.participantsHash || req.id;
  const name =
    req.conversationName ||
    req.fullName ||
    req.name ||
    [req.firstname, req.lastname].filter(Boolean).join(" ") ||
    "User";

  const avatar = getAvatarUrl(
    req.avatarUrl || req.avatar || req.conversationAvatar,
    req.gender
  );

  const isAccepted = req.status === "ACCEPTED" || req.status === "FRIENDS";
  const isSent = Boolean(req.isIssuer);

  const availableActions = isAccepted
    ? ["UNFRIEND", "BLOCK"]
    : isSent
      ? ["CANCEL_REQUEST"]
      : ["ACCEPT_REQUEST", "REJECT_REQUEST"];

  const handleProfileClick = () => {
    if (req.username || targetId) {
      navigate(`/u/${req.username || targetId}`);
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
        borderRadius: 3,
        border: "1px solid",
        borderColor: "divider",
        bgcolor: "background.paper",
        boxShadow: "0 1px 3px rgba(0, 0, 0, 0.05)",
        height: "100%",
        display: "flex",
        flexDirection: "column",
        overflow: "hidden",
        position: "relative",
        transition: "all 0.25s cubic-bezier(0.4, 0, 0.2, 1)",
        "&:hover": {
          transform: "translateY(-3px)",
          boxShadow: "0 8px 24px rgba(0, 0, 0, 0.09)",
        },
      }}
    >
      <Box
        onClick={handleProfileClick}
        onMouseEnter={handleMouseEnter}
        onMouseLeave={handleMouseLeave}
        sx={{
          cursor: "pointer",
          overflow: "hidden",
          aspectRatio: "1/1",
          bgcolor: "action.hover",
          position: "relative",
        }}
      >
        <CardMedia
          component="img"
          image={avatar}
          alt={name}
          sx={{
            width: "100%",
            height: "100%",
            objectFit: "cover",
            transition: "transform 0.3s ease",
            "&:hover": { transform: "scale(1.03)" },
          }}
        />
      </Box>

      <Box sx={{ p: 1.75, display: "flex", flexDirection: "column", flex: 1, gap: 0.5 }}>
        <Typography
          fontWeight={700}
          fontSize="0.95rem"
          noWrap
          onClick={handleProfileClick}
          onMouseEnter={handleMouseEnter}
          onMouseLeave={handleMouseLeave}
          sx={{
            cursor: "pointer",
            width: "fit-content",
            "&:hover": { color: "primary.main", textDecoration: "underline" },
          }}
        >
          {name}
        </Typography>

        {req.username && (
          <Typography variant="caption" color="text.secondary" noWrap sx={{ mt: -0.25 }}>
            @{req.username}
          </Typography>
        )}

        {req.mutualFriends || req.mutualFriendsCount ? (
          <Box sx={{ display: "flex", alignItems: "center", gap: 0.75, mt: 0.5 }}>
            <PeopleAltOutlinedIcon sx={{ fontSize: 15, color: "text.secondary" }} />
            <Typography variant="caption" color="text.secondary" fontWeight={500} noWrap>
              {req.mutualFriends || req.mutualFriendsCount} mutual friend
              {(req.mutualFriends || req.mutualFriendsCount) > 1 ? "s" : ""}
            </Typography>
          </Box>
        ) : (
          <Box sx={{ height: 18, mt: 0.5 }} />
        )}

        <Box sx={{ mt: "auto", pt: 1.5 }}>
          <RelationActionButtons
            targetUserId={targetId}
            targetUserName={name}
            availableActions={availableActions}
            status={req.status || "PENDING"}
            isIssuer={isSent}
            size="small"
            fullWidth
            layout={availableActions.length > 1 ? "column" : "compact"}
            onActionSuccess={(action) => {
              if (action === "ACCEPT_REQUEST") onConfirm?.(req);
              if (action === "REJECT_REQUEST" || action === "CANCEL_REQUEST") onDelete?.(targetId);
            }}
          />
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
        sx={{ pointerEvents: "none" }}
        slotProps={{
          paper: {
            sx: { pointerEvents: "auto", mt: 0.5 },
            onMouseEnter: handleCardMouseEnter,
            onMouseLeave: handleMouseLeave,
          },
        }}
      >
        <AuthorHoverCard userId={targetId} />
      </Popover>
    </Card>
  );
}