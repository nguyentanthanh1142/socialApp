import React, { useState, useRef } from "react";
import {
  Card,
  CardMedia,
  Typography,
  Box,
  Button,
  Tooltip,
  Chip,
  IconButton,
  Popover,
} from "@mui/material";
import CloseIcon from "@mui/icons-material/Close";
import PeopleAltOutlinedIcon from "@mui/icons-material/PeopleAltOutlined";
import { useNavigate } from "react-router-dom";
import RelationActionButtons from "./RelationActionButtons";
import AuthorHoverCard from "./AuthorHoverCard";
// 1. Import utility lấy avatar chuẩn Facebook
import { getAvatarUrl } from "@/utils/avatarUtils"; // Bạn chỉnh lại đúng đường dẫn utils trong dự án nhé

/**
 * Friend Suggestion Card adhering strictly to SuggestionResponse model
 * @param {Object} props
 * @param {import('../types/relationTypes').SuggestionResponse} props.suggestion
 * @param {Function} [props.onAddFriend] Callback when request sent
 * @param {Function} [props.onDismiss] Callback when dismissed
 * @param {Function} [props.onUserClick] Callback when avatar/name clicked
 */
export default function FriendSuggestionCard({
  suggestion,
  onAddFriend,
  onDismiss,
  onUserClick,
}) {
  const navigate = useNavigate();
  const [requestSent, setRequestSent] = useState(false);
  const [anchorEl, setAnchorEl] = useState(null);
  const timeoutRef = useRef(null);

  if (!suggestion) return null;

  const {
    userId,
    username,
    fullName = username || "User",
    avatarUrl,
    gender,
    mutualFriendsCount = 0,
    mutualFriendNames = [],
    headline,
    suggestionReason,
  } = suggestion;

  // 2. Dùng hàm getAvatarUrl để lấy avatar (có fallback sang SVG bóng người xám)
  const displayAvatar = getAvatarUrl(avatarUrl, gender);

  const handleDismiss = () => {
    onDismiss?.(userId);
  };

  // Điều hướng khi click vào tên hoặc avatar
  const handleProfileClick = () => {
    if (onUserClick) {
      onUserClick(userId);
    } else if (username || userId) {
      navigate(`/u/${username || userId}`);
    }
  };

  // --- XỬ LÝ HOVER CÓ DELAY CHỐNG NHẠY ---
  const handleMouseEnter = (event) => {
    const currentTarget = event.currentTarget;
    if (timeoutRef.current) clearTimeout(timeoutRef.current);

    // Chờ 350ms trước khi bật Hover Card
    timeoutRef.current = setTimeout(() => {
      setAnchorEl(currentTarget);
    }, 350);
  };

  const handleMouseLeave = () => {
    if (timeoutRef.current) clearTimeout(timeoutRef.current);

    // Đợi 200ms để user kịp rê chuột vào trong card
    timeoutRef.current = setTimeout(() => {
      setAnchorEl(null);
    }, 200);
  };

  const handleCardMouseEnter = () => {
    if (timeoutRef.current) clearTimeout(timeoutRef.current);
  };

  const mutualTooltip =
    mutualFriendNames.length > 0
      ? `Mutual with: ${mutualFriendNames.join(", ")}`
      : `${mutualFriendsCount} mutual friends`;

  return (
    <Card
      sx={{
        borderRadius: 3,
        border: "1px solid",
        borderColor: "divider",
        bgcolor: "background.paper",
        boxShadow: "0 1px 3px rgba(0,0,0,0.05)",
        height: "100%",
        display: "flex",
        flexDirection: "column",
        overflow: "hidden",
        position: "relative",
        transition: "all 0.25s cubic-bezier(0.4, 0, 0.2, 1)",
        "&:hover": {
          transform: "translateY(-3px)",
          boxShadow: "0 8px 24px rgba(0,0,0,0.09)",
        },
      }}
    >
      {/* Dismiss Button */}
      {onDismiss && (
        <Tooltip title="Remove suggestion">
          <IconButton
            size="small"
            onClick={handleDismiss}
            aria-label="dismiss suggestion"
            sx={{
              position: "absolute",
              top: 8,
              right: 8,
              zIndex: 2,
              bgcolor: "rgba(0,0,0,0.45)",
              color: "white",
              p: 0.5,
              "&:hover": {
                bgcolor: "rgba(0,0,0,0.7)",
              },
            }}
          >
            <CloseIcon sx={{ fontSize: 16 }} />
          </IconButton>
        </Tooltip>
      )}

      {/* Profile Image / Media */}
      <Box
        onClick={handleProfileClick}
        onMouseEnter={handleMouseEnter}
        onMouseLeave={handleMouseLeave}
        sx={{
          cursor: "pointer",
          overflow: "hidden",
          bgcolor: "action.hover",
          aspectRatio: "1/1",
          position: "relative",
        }}
      >
        <CardMedia
          component="img"
          image={displayAvatar}
          alt={fullName}
          sx={{
            width: "100%",
            height: "100%",
            objectFit: "cover",
            transition: "transform 0.3s ease",
            "&:hover": { transform: "scale(1.03)" },
          }}
        />

        {/* Suggestion Reason Badge */}
        {suggestionReason && (
          <Chip
            size="small"
            label={suggestionReason}
            sx={{
              position: "absolute",
              bottom: 8,
              left: 8,
              bgcolor: "rgba(0, 0, 0, 0.65)",
              color: "white",
              fontSize: "0.7rem",
              fontWeight: 600,
              height: 20,
              backdropFilter: "blur(4px)",
            }}
          />
        )}
      </Box>

      {/* User Details */}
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
          {fullName}
        </Typography>

        {username && (
          <Typography variant="caption" color="text.secondary" noWrap sx={{ mt: -0.25 }}>
            @{username}
          </Typography>
        )}

        {headline && (
          <Typography
            variant="caption"
            color="text.secondary"
            sx={{
              display: "-webkit-box",
              WebkitLineClamp: 1,
              WebkitBoxOrient: "vertical",
              overflow: "hidden",
              lineHeight: 1.3,
            }}
          >
            {headline}
          </Typography>
        )}

        {/* Mutual Friends */}
        {mutualFriendsCount > 0 ? (
          <Tooltip title={mutualTooltip} arrow>
            <Box sx={{ display: "flex", alignItems: "center", gap: 0.75, mt: 0.5 }}>
              <PeopleAltOutlinedIcon sx={{ fontSize: 15, color: "text.secondary" }} />
              <Typography variant="caption" color="text.secondary" fontWeight={500} noWrap>
                {mutualFriendsCount} mutual friend{mutualFriendsCount > 1 ? "s" : ""}
              </Typography>
            </Box>
          </Tooltip>
        ) : (
          <Box sx={{ height: 18, mt: 0.5 }} />
        )}

        <Box sx={{ mt: "auto", pt: 1.5, display: "flex", flexDirection: "column", gap: 1 }}>
          <RelationActionButtons
            targetUserId={userId}
            targetUserName={fullName}
            availableActions={requestSent ? ["CANCEL_REQUEST"] : ["SEND_REQUEST"]}
            status={requestSent ? "PENDING" : "NONE"}
            isIssuer={true}
            size="small"
            fullWidth
            onActionSuccess={(action) => {
              if (action === "SEND_REQUEST") setRequestSent(true);
              if (action === "CANCEL_REQUEST") setRequestSent(false);
              onAddFriend?.(userId);
            }}
          />

          {!requestSent && onDismiss && (
            <Button
              variant="outlined"
              color="inherit"
              size="small"
              fullWidth
              onClick={handleDismiss}
              sx={{
                borderRadius: 2,
                textTransform: "none",
                fontWeight: 600,
                fontSize: "0.8125rem",
                borderColor: "divider",
                color: "text.secondary",
                "&:hover": { bgcolor: "action.hover", borderColor: "divider" },
              }}
            >
              Remove
            </Button>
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
        sx={{ pointerEvents: "none" }}
        slotProps={{
          paper: {
            sx: { pointerEvents: "auto", mt: 0.5 },
            onMouseEnter: handleCardMouseEnter,
            onMouseLeave: handleMouseLeave,
          },
        }}
      >
        <AuthorHoverCard userId={userId} />
      </Popover>
    </Card>
  );
}