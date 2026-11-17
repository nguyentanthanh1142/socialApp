import React, { useState } from "react";
import {
  Box,
  Avatar,
  Typography,
  IconButton,
  Button,
  Menu,
  MenuItem,
  ListItemIcon,
  ListItemText,
  TextField,
  CircularProgress,
  Dialog,
  DialogTitle,
  DialogContent,
  DialogContentText,
  DialogActions,
} from "@mui/material";
import MoreHorizRoundedIcon from "@mui/icons-material/MoreHorizRounded";
import EditOutlinedIcon from "@mui/icons-material/EditOutlined";
import DeleteOutlineRoundedIcon from "@mui/icons-material/DeleteOutlineRounded";
import FavoriteRoundedIcon from "@mui/icons-material/FavoriteRounded";
import FavoriteBorderRoundedIcon from "@mui/icons-material/FavoriteBorderRounded";
import SubdirectoryArrowRightRoundedIcon from "@mui/icons-material/SubdirectoryArrowRightRounded";
import { useNavigate } from "react-router-dom";
import { getAvatarUrl } from "@/utils/avatarUtils";
import { formatRelativeTime } from "@/utils/dateUtils";
import {
  toggleLikeComment,
  updateComment,
  deleteComment,
  getRepliesByComment,
  createComment,
} from "../services/commentService";
import CommentInput from "./CommentInput";

/**
 * Single comment item component with full reply, like, edit, delete, and single media support.
 */
export default function CommentItem({
  comment,
  currentUser,
  postId,
  onUpdateComment,
  onDeleteComment,
  onReplyAdded,
  onPreviewImage,
  isReply = false,
}) {
  const navigate = useNavigate();

  const currentUserId = currentUser?.id || currentUser?.userId;
  const isOwner = Boolean(
    currentUserId &&
    (String(comment.userId) === String(currentUserId) ||
      (currentUser?.username && comment.username === currentUser.username))
  );

  // Like state
  const hasUserLiked = Boolean(
    comment.likes &&
    currentUserId &&
    (Array.isArray(comment.likes)
      ? comment.likes.includes(currentUserId)
      : comment.likes instanceof Set
        ? comment.likes.has(currentUserId)
        : Boolean(comment.likes[currentUserId]))
  );

  const [isLiked, setIsLiked] = useState(hasUserLiked);
  const [likeCount, setLikeCount] = useState(Number(comment.likeCount || 0));

  // Edit state
  const [isEditing, setIsEditing] = useState(false);
  const [editContent, setEditContent] = useState(comment.content || "");
  const [isSavingEdit, setIsSavingEdit] = useState(false);

  // 3-dot menu state
  const [menuAnchorEl, setMenuAnchorEl] = useState(null);
  const [deleteConfirmOpen, setDeleteConfirmOpen] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);

  // Reply state
  const [isReplying, setIsReplying] = useState(false);
  const [showReplies, setShowReplies] = useState(false);
  const [replies, setReplies] = useState([]);
  const [isLoadingReplies, setIsLoadingReplies] = useState(false);
  const [replyCount, setReplyCount] = useState(Number(comment.replyCount || 0));
  const [isSubmittingReply, setIsSubmittingReply] = useState(false);

  const authorName = comment.displayName || comment.username || "User";
  const avatarUrl = getAvatarUrl(
    comment.userAvatar || comment.avatar,
    comment.gender
  );

  // Determine single media type (Image or Video)
  const mediaUrl = comment.mediaUrl;
  const isVideo = Boolean(
    mediaUrl &&
    (comment.mediaType === "VIDEO" ||
      /\.(mp4|webm|ogg|mov)(\?.*)?$/i.test(mediaUrl) ||
      mediaUrl.includes("/video/upload/"))
  );
  const isImage = Boolean(mediaUrl && !isVideo);

  const handleAuthorClick = () => {
    if (comment.username) {
      navigate(`/u/${comment.username}`);
    }
  };

  const handleToggleLike = async () => {
    const nextLiked = !isLiked;
    setIsLiked(nextLiked);
    setLikeCount((prev) => Math.max(0, prev + (nextLiked ? 1 : -1)));

    try {
      await toggleLikeComment(comment.id);
    } catch (err) {
      console.error("Failed to toggle like on comment:", err);
      // Revert on error
      setIsLiked(!nextLiked);
      setLikeCount((prev) => Math.max(0, prev + (nextLiked ? -1 : 1)));
    }
  };

  const handleSaveEdit = async () => {
    const trimmed = editContent.trim();
    if (!trimmed && !mediaUrl) return;
    setIsSavingEdit(true);

    try {
      await updateComment(comment.id, trimmed);
      setIsEditing(false);
      if (onUpdateComment) {
        onUpdateComment(comment.id, trimmed);
      }
    } catch (err) {
      console.error("Failed to update comment:", err);
    } finally {
      setIsSavingEdit(false);
    }
  };

  const handleDelete = async () => {
    setIsDeleting(true);
    try {
      await deleteComment(comment.id);
      setDeleteConfirmOpen(false);
      if (onDeleteComment) {
        onDeleteComment(comment.id);
      }
    } catch (err) {
      console.error("Failed to delete comment:", err);
    } finally {
      setIsDeleting(false);
    }
  };

  const handleToggleReplies = async () => {
    if (!showReplies) {
      setShowReplies(true);
      if (replies.length === 0) {
        setIsLoadingReplies(true);
        try {
          const res = await getRepliesByComment(comment.id, 0, 50);
          setReplies(res?.data?.result || []);
        } catch (err) {
          console.error("Failed to fetch replies:", err);
        } finally {
          setIsLoadingReplies(false);
        }
      }
    } else {
      setShowReplies(false);
    }
  };

  const handleSendReply = async ({ content, file }) => {
    setIsSubmittingReply(true);

    const tempId = `temp-reply-${Date.now()}`;
    const optimisticReply = {
      id: tempId,
      postId,
      parentId: comment.id,
      userId: currentUserId,
      displayName: currentUser?.displayName || currentUser?.name || currentUser?.username || "You",
      username: currentUser?.username || "",
      userAvatar: currentUser?.avatarUrl || currentUser?.avatar,
      content,
      mediaUrl: file ? URL.createObjectURL(file) : null,
      mediaType: file?.type?.startsWith("video/") ? "VIDEO" : file ? "IMAGE" : null,
      createDate: new Date().toISOString(),
      likeCount: 0,
      likes: [],
    };

    setReplies((prev) => [...prev, optimisticReply]);
    setShowReplies(true);
    setReplyCount((prev) => prev + 1);

    try {
      const res = await createComment({
        postId,
        content,
        parentId: comment.id,
        file,
      });

      const serverReply = res?.data?.result;
      if (serverReply) {
        setReplies((prev) =>
          prev.map((r) => (r.id === tempId ? serverReply : r))
        );
        if (onReplyAdded) {
          onReplyAdded(comment.id, serverReply);
        }
      }
      setIsReplying(false);
    } catch (err) {
      console.error("Failed to send reply:", err);
      setReplies((prev) => prev.filter((r) => r.id !== tempId));
      setReplyCount((prev) => Math.max(0, prev - 1));
    } finally {
      setIsSubmittingReply(false);
    }
  };

  const handleReplyUpdate = (replyId, newContent) => {
    setReplies((prev) =>
      prev.map((r) => (r.id === replyId ? { ...r, content: newContent } : r))
    );
  };

  const handleReplyDelete = (replyId) => {
    setReplies((prev) => prev.filter((r) => r.id !== replyId));
    setReplyCount((prev) => Math.max(0, prev - 1));
  };

  return (
    <Box sx={{ display: "flex", flexDirection: "column", width: "100%", gap: 0.75 }}>
      <Box sx={{ display: "flex", gap: 1.25, alignItems: "flex-start", width: "100%" }}>
        {/* Author Avatar */}
        <Avatar
          src={avatarUrl}
          alt={authorName}
          onClick={handleAuthorClick}
          sx={{
            width: isReply ? 28 : 34,
            height: isReply ? 28 : 34,
            cursor: "pointer",
            flexShrink: 0,
            mt: 0.5,
            transition: "opacity 0.2s",
            "&:hover": { opacity: 0.85 },
          }}
        >
          {authorName[0]}
        </Avatar>

        {/* Bubble Content */}
        <Box sx={{ flex: 1, minWidth: 0 }}>
          <Box
            sx={{
              display: "inline-block",
              maxWidth: "100%",
              bgcolor: "#f0f2f5",
              borderRadius: 3,
              px: 2,
              py: 1,
              position: "relative",
            }}
          >
            {/* Header: Author username + 3-dot menu */}
            <Box sx={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 1 }}>
              <Typography
                variant="subtitle2"
                fontWeight={700}
                onClick={handleAuthorClick}
                sx={{
                  cursor: "pointer",
                  fontSize: isReply ? "0.82rem" : "0.88rem",
                  "&:hover": { textDecoration: "underline" },
                }}
              >
                {authorName}
              </Typography>

              {isOwner && !isEditing && (
                <>
                  <IconButton
                    size="small"
                    onClick={(e) => setMenuAnchorEl(e.currentTarget)}
                    sx={{ p: 0.25, ml: 1, color: "text.secondary" }}
                  >
                    <MoreHorizRoundedIcon sx={{ fontSize: 16 }} />
                  </IconButton>

                  <Menu
                    anchorEl={menuAnchorEl}
                    open={Boolean(menuAnchorEl)}
                    onClose={() => setMenuAnchorEl(null)}
                    anchorOrigin={{ vertical: "bottom", horizontal: "right" }}
                    transformOrigin={{ vertical: "top", horizontal: "right" }}
                  >
                    <MenuItem
                      onClick={() => {
                        setMenuAnchorEl(null);
                        setEditContent(comment.content || "");
                        setIsEditing(true);
                      }}
                    >
                      <ListItemIcon>
                        <EditOutlinedIcon fontSize="small" />
                      </ListItemIcon>
                      <ListItemText primary="Chỉnh sửa" />
                    </MenuItem>
                    <MenuItem
                      onClick={() => {
                        setMenuAnchorEl(null);
                        setDeleteConfirmOpen(true);
                      }}
                      sx={{ color: "error.main" }}
                    >
                      <ListItemIcon sx={{ color: "error.main" }}>
                        <DeleteOutlineRoundedIcon fontSize="small" />
                      </ListItemIcon>
                      <ListItemText primary="Xóa bình luận" />
                    </MenuItem>
                  </Menu>
                </>
              )}
            </Box>

            {/* Content: Edit Mode or Normal Text */}
            {isEditing ? (
              <Box sx={{ mt: 1, minWidth: 200 }}>
                <TextField
                  fullWidth
                  multiline
                  minRows={1}
                  maxRows={4}
                  size="small"
                  value={editContent}
                  onChange={(e) => setEditContent(e.target.value)}
                  variant="outlined"
                  sx={{ bgcolor: "background.paper", borderRadius: 1 }}
                />
                <Box sx={{ display: "flex", justifyContent: "flex-end", gap: 1, mt: 1 }}>
                  <Button
                    size="small"
                    onClick={() => setIsEditing(false)}
                    sx={{ textTransform: "none", fontSize: "0.78rem" }}
                  >
                    Hủy
                  </Button>
                  <Button
                    size="small"
                    variant="contained"
                    onClick={handleSaveEdit}
                    disabled={isSavingEdit || (!editContent.trim() && !mediaUrl)}
                    sx={{ textTransform: "none", fontSize: "0.78rem" }}
                  >
                    {isSavingEdit ? <CircularProgress size={14} /> : "Lưu"}
                  </Button>
                </Box>
              </Box>
            ) : (
              comment.content && (
                <Typography
                  variant="body2"
                  sx={{
                    wordBreak: "break-word",
                    whiteSpace: "pre-line",
                    fontSize: isReply ? "0.84rem" : "0.9rem",
                    color: "text.primary",
                    mt: 0.25,
                  }}
                >
                  {comment.content}
                </Typography>
              )
            )}

            {/* Media Attachment (Only 1 image OR 1 video) */}
            {mediaUrl && (
              <Box sx={{ mt: 1, maxWidth: "100%", overflow: "hidden" }}>
                {isVideo ? (
                  <Box
                    component="video"
                    src={mediaUrl}
                    controls
                    playsInline
                    preload="metadata"
                    sx={{
                      display: "block",
                      maxWidth: "100%",
                      width: "auto",
                      maxHeight: isReply ? 200 : 260,
                      borderRadius: 2,
                      bgcolor: "black",
                      border: "1px solid rgba(0,0,0,0.08)",
                    }}
                  />
                ) : (
                  <Box
                    component="img"
                    src={mediaUrl}
                    alt="Comment media"
                    onClick={() => onPreviewImage && onPreviewImage(mediaUrl)}
                    sx={{
                      display: "block",
                      maxWidth: "100%",
                      width: "auto",
                      maxHeight: isReply ? 200 : 260,
                      borderRadius: 2,
                      objectFit: "cover",
                      cursor: "pointer",
                      border: "1px solid rgba(0,0,0,0.08)",
                      transition: "opacity 0.2s, transform 0.2s",
                      "&:hover": { opacity: 0.9, transform: "scale(1.01)" },
                    }}
                  />
                )}
              </Box>
            )}
          </Box>

          {/* Action Row: Timestamp, Like, Reply, Like badge */}
          <Box sx={{ display: "flex", alignItems: "center", gap: 1.5, ml: 1.5, mt: 0.4 }}>
            <Typography variant="caption" color="text.secondary" sx={{ fontSize: "0.75rem" }}>
              {formatRelativeTime(comment.createDate || comment.createDate)}
            </Typography>

            {/* Like Action */}
            <Typography
              variant="caption"
              onClick={handleToggleLike}
              sx={{
                fontSize: "0.75rem",
                fontWeight: isLiked ? 700 : 600,
                color: isLiked ? "primary.main" : "text.secondary",
                cursor: "pointer",
                "&:hover": { textDecoration: "underline" },
              }}
            >
              Thích
            </Typography>

            {/* Reply Action (only top-level comments or replies allow replying) */}
            <Typography
              variant="caption"
              onClick={() => setIsReplying((prev) => !prev)}
              sx={{
                fontSize: "0.75rem",
                fontWeight: 600,
                color: "text.secondary",
                cursor: "pointer",
                "&:hover": { textDecoration: "underline" },
              }}
            >
              Phản hồi
            </Typography>

            {/* Like Counter Badge */}
            {likeCount > 0 && (
              <Box
                sx={{
                  display: "inline-flex",
                  alignItems: "center",
                  gap: 0.4,
                  bgcolor: "background.paper",
                  boxShadow: "0 1px 3px rgba(0,0,0,0.12)",
                  px: 0.6,
                  py: 0.15,
                  borderRadius: 2,
                  ml: 0.5,
                }}
              >
                <FavoriteRoundedIcon sx={{ fontSize: 12, color: "#e41e3f" }} />
                <Typography variant="caption" sx={{ fontSize: "0.72rem", fontWeight: 600 }}>
                  {likeCount}
                </Typography>
              </Box>
            )}
          </Box>

          {/* Toggle View Replies Button (For root comments with replies) */}
          {!isReply && replyCount > 0 && (
            <Box sx={{ mt: 0.75, ml: 1 }}>
              <Button
                size="small"
                startIcon={<SubdirectoryArrowRightRoundedIcon sx={{ transform: "rotate(0deg)" }} />}
                onClick={handleToggleReplies}
                sx={{
                  textTransform: "none",
                  fontWeight: 600,
                  fontSize: "0.8rem",
                  color: "text.secondary",
                  py: 0.25,
                }}
              >
                {showReplies
                  ? "Ẩn phản hồi"
                  : `Xem ${replyCount} phản hồi`}
              </Button>
            </Box>
          )}

          {/* Nested Replies List */}
          {showReplies && (
            <Box
              sx={{
                mt: 1,
                pl: 2,
                borderLeft: "2px solid #e4e6eb",
                display: "flex",
                flexDirection: "column",
                gap: 1.5,
              }}
            >
              {isLoadingReplies ? (
                <Box sx={{ display: "flex", alignItems: "center", gap: 1, py: 1 }}>
                  <CircularProgress size={16} />
                  <Typography variant="caption" color="text.secondary">
                    Đang tải phản hồi...
                  </Typography>
                </Box>
              ) : (
                replies.map((reply) => (
                  <CommentItem
                    key={reply.id}
                    comment={reply}
                    currentUser={currentUser}
                    postId={postId}
                    onUpdateComment={handleReplyUpdate}
                    onDeleteComment={handleReplyDelete}
                    onPreviewImage={onPreviewImage}
                    isReply={true}
                  />
                ))
              )}
            </Box>
          )}

          {/* Inline Reply Input Box */}
          {isReplying && (
            <Box sx={{ mt: 1.25, pl: isReply ? 0 : 2 }}>
              <CommentInput
                currentUser={currentUser}
                onSubmit={handleSendReply}
                placeholder={`Trả lời ${authorName}...`}
                autoFocus={true}
                onCancel={() => setIsReplying(false)}
                isSubmitting={isSubmittingReply}
                compact={true}
              />
            </Box>
          )}
        </Box>
      </Box>

      {/* Delete Confirmation Dialog */}
      <Dialog
        open={deleteConfirmOpen}
        onClose={() => setDeleteConfirmOpen(false)}
        maxWidth="xs"
        fullWidth
      >
        <DialogTitle sx={{ fontWeight: 700 }}>Xóa bình luận?</DialogTitle>
        <DialogContent>
          <DialogContentText>
            Bạn có chắc chắn muốn xóa bình luận này không? Thao tác này không thể hoàn tác.
          </DialogContentText>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button onClick={() => setDeleteConfirmOpen(false)} sx={{ textTransform: "none" }}>
            Hủy
          </Button>
          <Button
            onClick={handleDelete}
            color="error"
            variant="contained"
            disabled={isDeleting}
            sx={{ textTransform: "none" }}
          >
            {isDeleting ? <CircularProgress size={16} color="inherit" /> : "Xóa"}
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
}

