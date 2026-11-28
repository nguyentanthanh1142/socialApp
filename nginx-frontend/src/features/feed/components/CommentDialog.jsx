import React, { useState, useEffect, useCallback, useMemo, useRef } from "react";
import {
  Box,
  Dialog,
  Typography,
  Avatar,
  IconButton,
  Button,
  CircularProgress,
  Snackbar,
  Alert,
  Divider,
} from "@mui/material";
import CloseRoundedIcon from "@mui/icons-material/CloseRounded";
import ChatOutlinedIcon from "@mui/icons-material/ChatOutlined";
import { useNavigate } from "react-router-dom";
import { useUser } from "@/providers/UserProvider";
import { getAvatarUrl } from "@/utils/avatarUtils";
import { formatRelativeTime, getPostDisplayTime } from "@/utils/dateUtils";
import EmptyState from "@/components/EmptyState";
import { getCommentsByPost, createComment } from "../services/commentService";
import CommentItem from "./CommentItem";
import CommentInput from "./CommentInput";

const isVideoUrl = (url, mimeType = "", type = "") => {
  if (type === "video" || type === "VIDEO") return true;
  if (mimeType && mimeType.startsWith("video/")) return true;
  if (!url || typeof url !== "string") return false;
  return (
    url.startsWith("data:video") ||
    url.includes("/video/upload/") ||
    /\.(mp4|webm|ogg|mov)(\?.*)?$/i.test(url)
  );
};

/**
 * Modern Facebook-style Comment Dialog.
 * Supports root comments, replies, like toggle, editing/deleting,
 * and uploading/displaying exactly 1 image OR 1 video.
 */
export default function CommentDialog({
  open,
  onClose,
  selectedPost,
  onCommentAdded,
  currentUser: propCurrentUser,
}) {
  const navigate = useNavigate();
  const { currentUser: contextUser } = useUser();
  const currentUser = propCurrentUser || contextUser;

  const postId = selectedPost?.postId || selectedPost?.id;
  const currentUserId = currentUser?.id || currentUser?.userId;

  const scrollContainerRef = useRef(null);

  const [comments, setComments] = useState([]);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(true);
  const [isLoading, setIsLoading] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);

  // Lightbox preview for media
  const [previewImageUrl, setPreviewImageUrl] = useState(null);

  // Toast feedback
  const [toast, setToast] = useState({
    open: false,
    message: "",
    severity: "success",
  });

  const showToast = (message, severity = "success") => {
    setToast({ open: true, message, severity });
  };

  const fetchComments = useCallback(
    async (targetPostId, pageToLoad) => {
      if (!targetPostId) return;
      setIsLoading(true);

      try {
        const response = await getCommentsByPost(targetPostId, pageToLoad, 10);
        const incoming = response?.data?.result || [];

        setComments((prev) => {
          if (pageToLoad === 0) return incoming;
          const existingIds = new Set(prev.map((c) => c.id));
          const newComments = incoming.filter((c) => !existingIds.has(c.id));
          return [...prev, ...newComments];
        });

        setHasMore(incoming.length >= 10);
      } catch (error) {
        console.error("Failed to load comments:", error);
        showToast("Không thể tải bình luận. Vui lòng thử lại sau.", "error");
      } finally {
        setIsLoading(false);
      }
    },
    []
  );

  useEffect(() => {
    if (open && postId) {
      setPage(0);
      setComments([]);
      setHasMore(true);
      fetchComments(postId, 0);
      if (scrollContainerRef.current) {
        scrollContainerRef.current.scrollTop = 0;
      }
    }
  }, [open, postId, fetchComments]);

  const handleLoadMore = () => {
    if (isLoading || !hasMore || !postId) return;
    const nextPage = page + 1;
    setPage(nextPage);
    fetchComments(postId, nextPage);
  };

  const handleCreateRootComment = async ({ content, file }) => {
    if (!postId) return;
    setIsSubmitting(true);

    const tempId = `temp-${Date.now()}`;
    const optimisticComment = {
      id: tempId,
      postId,
      userId: currentUserId,
      displayName: currentUser?.displayName || currentUser?.name || currentUser?.username || "You",
      username: currentUser?.username || "",
      userAvatar: currentUser?.avatarUrl || currentUser?.avatar,
      content,
      mediaUrl: file ? URL.createObjectURL(file) : null,
      mediaType: file?.type?.startsWith("video/")
        ? "VIDEO"
        : file
          ? "IMAGE"
          : null,
      createDate: new Date().toISOString(),
      likeCount: 0,
      replyCount: 0,
      likes: [],
    };

    // Prepend new comment to display at top
    setComments((prev) => [optimisticComment, ...prev]);

    try {
      const response = await createComment({
        postId,
        content,
        parentId: null,
        file,
      });

      const realComment = response?.data?.result;
      if (realComment) {
        setComments((prev) =>
          prev.map((c) => (c.id === tempId ? realComment : c))
        );
      }

      if (onCommentAdded) {
        onCommentAdded(postId);
      }
    } catch (err) {
      console.error("Failed to create comment:", err);
      setComments((prev) => prev.filter((c) => c.id !== tempId));
      showToast("Gửi bình luận thất bại. Vui lòng thử lại.", "error");
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleUpdateComment = (commentId, newContent) => {
    setComments((prev) =>
      prev.map((c) => (c.id === commentId ? { ...c, content: newContent } : c))
    );
    showToast("Bình luận đã được cập nhật!");
  };

  const handleDeleteComment = (commentId) => {
    setComments((prev) => prev.filter((c) => c.id !== commentId));
    showToast("Bình luận đã được xóa!");
  };

  const handleReplyAdded = (parentCommentId, newReply) => {
    setComments((prev) =>
      prev.map((c) =>
        c.id === parentCommentId
          ? { ...c, replyCount: (c.replyCount || 0) + 1 }
          : c
      )
    );
    if (onCommentAdded && postId) {
      onCommentAdded(postId);
    }
  };

  const postAuthorName = selectedPost?.name || selectedPost?.authorName || "User";
  const postAvatar = getAvatarUrl(
    selectedPost?.avatarUrl || selectedPost?.avatar,
    selectedPost?.gender
  );

  // Parse all attached post media (images & videos) safely
  const postMediaList = useMemo(() => {
    if (!selectedPost) return [];

    let rawList = [];

    if (Array.isArray(selectedPost.files) && selectedPost.files.length > 0) {
      rawList = [...selectedPost.files];
    } else {
      if (Array.isArray(selectedPost.images)) rawList.push(...selectedPost.images);
      if (Array.isArray(selectedPost.videos)) rawList.push(...selectedPost.videos);
      if (Array.isArray(selectedPost.videoUrls)) rawList.push(...selectedPost.videoUrls);
      if (Array.isArray(selectedPost.media)) rawList.push(...selectedPost.media);
    }

    const seenUrls = new Set();
    const result = [];

    for (const item of rawList) {
      if (!item) continue;

      if (typeof item === "string") {
        if (!seenUrls.has(item)) {
          seenUrls.add(item);
          result.push({
            url: item,
            type: isVideoUrl(item) ? "video" : "image",
          });
        }
        continue;
      }

      const rawFile = item.file || (item instanceof File ? item : null);
      const url =
        item.url ||
        item.preview ||
        (rawFile ? URL.createObjectURL(rawFile) : null);

      if (!url || seenUrls.has(url)) continue;
      seenUrls.add(url);

      const mimeType = rawFile?.type || item.type || item.mimeType || "";
      const itemType = item.type || item.fileType || item.mediaType || "";
      const isVid = isVideoUrl(url, mimeType, itemType);

      result.push({
        url,
        type: isVid ? "video" : "image",
        ...item,
      });
    }

    return result;
  }, [selectedPost]);

  const handleAuthorClick = () => {
    const target = selectedPost?.username || selectedPost?.authorUsername;
    if (target) {
      onClose?.();
      navigate(`/u/${target}`);
    }
  };

  return (
    <>
      <Dialog
        open={open}
        onClose={onClose}
        fullWidth
        maxWidth="sm"
        PaperProps={{
          sx: {
            borderRadius: 3,
            height: "82vh",
            maxHeight: 760,
            display: "flex",
            flexDirection: "column",
            overflow: "hidden",
          },
        }}
      >
        {selectedPost && (
          <Box sx={{ display: "flex", flexDirection: "column", height: "100%", overflow: "hidden" }}>
            {/* ── Dialog Header ── */}
            <Box
              sx={{
                px: 2.5,
                py: 1.5,
                display: "flex",
                alignItems: "center",
                justifyContent: "space-between",
                borderBottom: "1px solid",
                borderColor: "divider",
                flexShrink: 0,
              }}
            >
              <Typography variant="h6" fontWeight={700} fontSize="1.05rem">
                Bình luận
              </Typography>
              <IconButton size="small" onClick={onClose} sx={{ color: "text.secondary" }}>
                <CloseRoundedIcon fontSize="small" />
              </IconButton>
            </Box>

            {/* ── Scrollable Body: Post Details + Comments ── */}
            <Box
              ref={scrollContainerRef}
              sx={{
                flex: 1,
                overflowY: "auto",
                px: 2.5,
                py: 2,
                display: "flex",
                flexDirection: "column",
              }}
            >
              {/* ── Original Post Section ── */}
              <Box
                sx={{
                  pb: 2,
                  mb: 2,
                  borderBottom: "1px solid",
                  borderColor: "divider",
                }}
              >
                {/* Author Info */}
                <Box
                  sx={{
                    display: "flex",
                    alignItems: "center",
                    gap: 1.5,
                  }}
                >
                  <Avatar
                    src={postAvatar}
                    alt={postAuthorName}
                    onClick={handleAuthorClick}
                    sx={{
                      width: 42,
                      height: 42,
                      flexShrink: 0,
                      cursor: (selectedPost?.username || selectedPost?.authorUsername) ? "pointer" : "default",
                      transition: "opacity 0.2s",
                      "&:hover": {
                        opacity: (selectedPost?.username || selectedPost?.authorUsername) ? 0.85 : 1,
                      },
                    }}
                  >
                    {postAuthorName[0]}
                  </Avatar>
                  <Box sx={{ minWidth: 0, flex: 1 }}>
                    <Typography
                      variant="subtitle2"
                      fontWeight={700}
                      onClick={handleAuthorClick}
                      noWrap
                      sx={{
                        cursor: (selectedPost?.username || selectedPost?.authorUsername) ? "pointer" : "default",
                        display: "inline-block",
                        "&:hover": {
                          textDecoration: (selectedPost?.username || selectedPost?.authorUsername) ? "underline" : "none",
                        },
                      }}
                    >
                      {postAuthorName}
                    </Typography>
                    <Typography variant="caption" color="text.secondary" display="block">
                      {getPostDisplayTime(selectedPost)}
                    </Typography>
                  </Box>
                </Box>

                {/* Post Content Text */}
                {selectedPost.content && (
                  <Typography
                    variant="body1"
                    sx={{
                      mt: 1.25,
                      mb: postMediaList.length > 0 ? 1.5 : 0.5,
                      fontSize: "0.93rem",
                      lineHeight: 1.55,
                      wordBreak: "break-word",
                      whiteSpace: "pre-line",
                      color: "text.primary",
                    }}
                  >
                    {selectedPost.content}
                  </Typography>
                )}

                {/* Post Media Gallery (Images & Videos) */}
                {postMediaList.length > 0 && (
                  <Box
                    sx={{
                      display: "grid",
                      gap: 1.25,
                      mt: 1.25,
                      borderRadius: 2,
                      overflow: "hidden",
                      gridTemplateColumns:
                        postMediaList.length === 1
                          ? "1fr"
                          : postMediaList.length === 2 || postMediaList.length === 4
                            ? "repeat(2, 1fr)"
                            : "repeat(3, 1fr)",
                    }}
                  >
                    {postMediaList.map((media, idx) => {
                      const isVideo = media.type === "video";
                      const isSingle = postMediaList.length === 1;

                      return isVideo ? (
                        <Box
                          key={idx}
                          component="video"
                          src={media.url}
                          controls
                          playsInline
                          preload="metadata"
                          sx={{
                            width: "100%",
                            height: isSingle ? "auto" : 200,
                            maxHeight: isSingle ? 380 : 200,
                            borderRadius: 1.5,
                            bgcolor: "black",
                            objectFit: isSingle ? "contain" : "cover",
                            display: "block",
                          }}
                        />
                      ) : (
                        <Box
                          key={idx}
                          component="img"
                          src={media.url}
                          alt={`Media ${idx + 1}`}
                          onClick={() => setPreviewImageUrl(media.url)}
                          sx={{
                            width: "100%",
                            height: isSingle ? "auto" : 200,
                            maxHeight: isSingle ? 400 : 200,
                            borderRadius: 1.5,
                            objectFit: "cover",
                            cursor: "pointer",
                            display: "block",
                            transition: "opacity 0.2s, transform 0.2s",
                            "&:hover": { opacity: 0.9, transform: "scale(1.01)" },
                          }}
                        />
                      );
                    })}
                  </Box>
                )}
              </Box>

              {/* ── Comments Header ── */}
              <Box sx={{ mb: 1.5, display: "flex", alignItems: "center", justifyContent: "space-between" }}>
                <Typography variant="subtitle2" fontWeight={700} color="text.secondary">
                  Bình luận {selectedPost.commentCount != null ? `(${selectedPost.commentCount})` : ""}
                </Typography>
              </Box>

              {/* ── Comments List ── */}
              <Box sx={{ display: "flex", flexDirection: "column", gap: 2 }}>
                {isLoading && comments.length === 0 ? (
                  <Box sx={{ display: "flex", justifyContent: "center", py: 4 }}>
                    <CircularProgress size={30} />
                  </Box>
                ) : comments.length === 0 ? (
                  <EmptyState
                    icon={ChatOutlinedIcon}
                    title="Chưa có bình luận nào"
                    description="Hãy là người đầu tiên chia sẻ suy nghĩ về bài viết này."
                    sx={{ my: 2, py: 3 }}
                  />
                ) : (
                  <>
                    {comments.map((comment) => (
                      <CommentItem
                        key={comment.id}
                        comment={comment}
                        currentUser={currentUser}
                        postId={postId}
                        onUpdateComment={handleUpdateComment}
                        onDeleteComment={handleDeleteComment}
                        onReplyAdded={handleReplyAdded}
                        onPreviewImage={(url) => setPreviewImageUrl(url)}
                      />
                    ))}

                    {/* Load more comments button */}
                    {hasMore && (
                      <Box sx={{ textAlign: "center", mt: 1, mb: 1 }}>
                        <Button
                          size="small"
                          onClick={handleLoadMore}
                          disabled={isLoading}
                          sx={{ textTransform: "none", fontWeight: 600, fontSize: "0.82rem" }}
                        >
                          {isLoading ? <CircularProgress size={18} /> : "Tải thêm bình luận cũ hơn"}
                        </Button>
                      </Box>
                    )}
                  </>
                )}
              </Box>
            </Box>

            <Divider />

            {/* ── Main Comment Input Footer (Allows 1 Image or 1 Video) ── */}
            <Box
              sx={{
                p: 2,
                bgcolor: "background.paper",
                flexShrink: 0,
              }}
            >
              <CommentInput
                currentUser={currentUser}
                onSubmit={handleCreateRootComment}
                placeholder="Viết bình luận công khai..."
                isSubmitting={isSubmitting}
                compact={false}
              />
            </Box>
          </Box>
        )}
      </Dialog>

      {/* ── Lightbox Image/Video Preview Dialog ── */}
      <Dialog
        open={Boolean(previewImageUrl)}
        onClose={() => setPreviewImageUrl(null)}
        maxWidth="md"
        PaperProps={{
          sx: { bgcolor: "black", borderRadius: 2, p: 1, position: "relative" },
        }}
      >
        <IconButton
          onClick={() => setPreviewImageUrl(null)}
          sx={{
            position: "absolute",
            top: 8,
            right: 8,
            zIndex: 10,
            color: "white",
            bgcolor: "rgba(0,0,0,0.6)",
            "&:hover": { bgcolor: "rgba(0,0,0,0.8)" },
          }}
        >
          <CloseRoundedIcon />
        </IconButton>
        {previewImageUrl && (
          isVideoUrl(previewImageUrl) ? (
            <Box
              component="video"
              src={previewImageUrl}
              controls
              autoPlay
              sx={{
                maxWidth: "100%",
                maxHeight: "80vh",
                objectFit: "contain",
                display: "block",
                borderRadius: 1,
              }}
            />
          ) : (
            <Box
              component="img"
              src={previewImageUrl}
              alt="Full preview"
              sx={{
                maxWidth: "100%",
                maxHeight: "80vh",
                objectFit: "contain",
                display: "block",
                borderRadius: 1,
              }}
            />
          )
        )}
      </Dialog>

      {/* ── Toast Notification Feedback ── */}
      <Snackbar
        open={toast.open}
        autoHideDuration={3500}
        onClose={() => setToast((prev) => ({ ...prev, open: false }))}
      >
        <Alert severity={toast.severity} sx={{ width: "100%" }}>
          {toast.message}
        </Alert>
      </Snackbar>
    </>
  );
}
