import React, { useState, useEffect, useRef, useCallback } from "react";
import { useParams, useNavigate } from "react-router-dom";
import { Box, Card, Snackbar, Alert } from "@mui/material";
import FeedList from "@/features/feed/components/FeedList";
import DialogCreatePost from "@/features/feed/components/DialogCreatePost";
import CommentDialog from "@/features/feed/components/CommentDialog";
import ProfileImagePreviewDialog from "./ProfileImagePreviewDialog";
import ProfileInfoCard from "./ProfileInfoCard";
import ProfileSidebarPhotos from "./ProfileSidebarPhotos";
import {
  getPostsByUsername,
  createPost,
  likePost,
} from "@/features/feed/services/postService";
import { useUser } from "@/providers/UserProvider";
import { getAvatarUrl } from "@/utils/avatarUtils";
import { formatRelativeTime, parseValidDate } from "@/utils/dateUtils";

export default function ProfilePosts({
  user,
  onNavigateTab,
  onEditProfile,
  onViewAllPhotos,
}) {
  const { username: paramUsername } = useParams();
  const navigate = useNavigate();
  const { currentUser } = useUser();

  const targetUsername = user?.username || paramUsername;

  // Determine if viewing own profile
  const targetUserId = user?.userId || user?.id;
  const isMe =
    user?.isSelf === true ||
    Boolean(
      currentUser &&
        ((targetUserId &&
          (String(currentUser.id) === String(targetUserId) ||
            String(currentUser.userId) === String(targetUserId))) ||
          (currentUser.username &&
            targetUsername &&
            String(currentUser.username).toLowerCase() ===
              String(targetUsername).toLowerCase()))
    );

  const userDisplayName =
    user?.fullName ||
    [user?.firstName || user?.firstname, user?.lastName || user?.lastname]
      .filter(Boolean)
      .join(" ")
      .trim() ||
    user?.name ||
    targetUsername ||
    "User";

  // State for posts & pagination
  const [posts, setPosts] = useState([]);
  const [loading, setLoading] = useState(false);
  const [feedError, setFeedError] = useState(null);
  const [hasMore, setHasMore] = useState(true);

  // Pagination refs
  const checkpointRef = useRef(null);
  const isLoadingRef = useRef(false);
  const observer = useRef(null);

  // Create post state
  const [createDialogOpen, setCreateDialogOpen] = useState(false);
  const [newPostContent, setNewPostContent] = useState("");
  const [selectedImages, setSelectedImages] = useState([]);

  // Comment dialog state
  const [commentDialogOpen, setCommentDialogOpen] = useState(false);
  const [selectedPost, setSelectedPost] = useState(null);

  // Image preview lightbox state
  const [previewOpen, setPreviewOpen] = useState(false);
  const [previewImages, setPreviewImages] = useState([]);
  const [currentImageIndex, setCurrentImageIndex] = useState(0);

  // Toast feedback state
  const [snackbar, setSnackbar] = useState({
    open: false,
    message: "",
    severity: "success",
  });

  const showToast = (message, severity = "success") => {
    setSnackbar({ open: true, message, severity });
  };

  // Post normalization to match feed PostCard expectations
  const normalizePost = useCallback(
    (post) => {
      const files = Array.isArray(post.files) ? post.files : [];
      const images =
        post.images ||
        files
          .map((file) => (typeof file === "string" ? file : file?.url))
          .filter(Boolean) ||
        [];

      const isPostAuthor =
        post.username && targetUsername
          ? String(post.username).toLowerCase() ===
            String(targetUsername).toLowerCase()
          : true;

      const authorName =
        post.name ||
        post.authorName ||
        (isPostAuthor ? userDisplayName : null) ||
        post.username ||
        userDisplayName;

      const authorAvatar = getAvatarUrl(
        post.avatarUrl ||
          post.avatar ||
          (isPostAuthor ? user?.avatarUrl || user?.avatar : ""),
        post.gender || (isPostAuthor ? user?.gender : undefined)
      );

      const rawCreated =
        post.createdAt ||
        post.createdDate ||
        post.createDate ||
        new Date().toISOString();
      const parsed = parseValidDate(rawCreated);
      const createdDate = parsed ? parsed.toISOString() : new Date().toISOString();

      const isPostOwner = Boolean(
        post.mine ??
          post.isMine ??
          (currentUser &&
            (String(currentUser.id) === String(post.userId) ||
              String(currentUser.userId) === String(post.userId) ||
              (currentUser.username &&
                post.username &&
                String(currentUser.username).toLowerCase() ===
                  String(post.username).toLowerCase())))
      );

      return {
        ...post,
        postId: post.postId ?? post.id,
        userId: post.userId ?? user?.userId ?? user?.id,
        name: authorName,
        authorName,
        username: post.username || targetUsername,
        avatarUrl: authorAvatar,
        avatar: authorAvatar,
        createdDate,
        createdAt: rawCreated,
        timestamp: formatRelativeTime(rawCreated),
        images,
        files: files.length
          ? files.map((f) => (typeof f === "string" ? { url: f } : f))
          : images.map((url) => ({ url })),
        likeCount: post.likeCount ?? post.likesCount ?? 0,
        commentCount:
          post.commentCount ?? (post.comments ? post.comments.length : 0),
        liked: Boolean(post.liked || post.isLiked),
        saved: Boolean(post.saved || post.isSaved),
        privacy: post.postPrivacy || post.privacy || "PUBLIC",
        postPrivacy: post.postPrivacy || post.privacy || "PUBLIC",
        isMine: isPostOwner,
        mine: isPostOwner,
        actions:
          post.actions && post.actions.length > 0
            ? post.actions
            : isPostOwner
            ? ["EDIT", "DELETE", "SAVE", "SHARE"]
            : ["HIDE", "REPORT", "SAVE", "SHARE"],
        isRead: Boolean(post.read ?? post.isRead),
      };
    },
    [user, userDisplayName, currentUser, targetUsername]
  );

  // Optimistic post builder for new posts
  const buildOptimisticPost = (content, imagePreviews = [], privacy = "PUBLIC") => {
    const list = Array.isArray(imagePreviews) ? imagePreviews : [imagePreviews];

    const files = list
      .map((item) => {
        if (!item) return null;
        if (typeof item === "string") return { url: item };

        const rawFile = item instanceof File ? item : item.file;
        const url =
          item.url ||
          item.preview ||
          (rawFile ? URL.createObjectURL(rawFile) : null);

        if (!url) return null;

        const mimeType = rawFile?.type || item.type || "";
        const isVideo =
          mimeType.startsWith("video/") ||
          url.includes("data:video") ||
          /\.(mp4|webm|ogg|mov)$/i.test(rawFile?.name || url);

        return {
          url,
          file: rawFile || item,
          type: isVideo ? "video" : "image",
          fileType: isVideo ? "video" : "image",
          mediaType: isVideo ? "video" : "image",
        };
      })
      .filter(Boolean);

    const images = files.filter((f) => f.type === "image").map((f) => f.url);

    return normalizePost({
      postId: `temp-${Date.now()}`,
      name: currentUser?.name || userDisplayName,
      authorName: currentUser?.name || userDisplayName,
      username: currentUser?.username || targetUsername,
      avatarUrl: currentUser?.avatarUrl || user?.avatarUrl || "",
      avatar: currentUser?.avatarUrl || user?.avatarUrl || "",
      createdAt: new Date().toISOString(),
      createdDate: new Date().toISOString(),
      content,
      images,
      files,
      likeCount: 0,
      commentCount: 0,
      liked: false,
      privacy: privacy || "PUBLIC",
      postPrivacy: privacy || "PUBLIC",
      mine: true,
      isMine: true,
      actions: ["EDIT", "DELETE", "SAVE", "SHARE"],
    });
  };

  // Load posts by checkpoint
  const loadPosts = useCallback(
    async (checkpoint = null) => {
      if (!targetUsername) return;
      if (isLoadingRef.current) return;
      isLoadingRef.current = true;
      setLoading(true);
      setFeedError(null);

      try {
        const response = await getPostsByUsername(targetUsername, checkpoint);
        const result =
          response?.data?.result || response?.result || response?.data || {};
        const incomingPosts = Array.isArray(result) ? result : result.data || [];

        setPosts((prevPosts) => {
          const existingIds = new Set(prevPosts.map((p) => p.postId));
          const newPosts = incomingPosts
            .map(normalizePost)
            .filter((p) => !existingIds.has(p.postId));
          return checkpoint === null
            ? incomingPosts.map(normalizePost)
            : [...prevPosts, ...newPosts];
        });

        checkpointRef.current = result.nextCheckpoint ?? null;
        const canLoadMore =
          Boolean(result.hasNext ?? (incomingPosts.length >= 10)) &&
          incomingPosts.length > 0;
        setHasMore(canLoadMore);
      } catch (error) {
        console.error("Failed to load user posts:", error);
        setFeedError("Unable to load posts. Please try again.");
        setHasMore(false);
      } finally {
        isLoadingRef.current = false;
        setLoading(false);
      }
    },
    [targetUsername, normalizePost]
  );

  // Trigger initial fetch or reset on username change
  useEffect(() => {
    if (!targetUsername) return;
    checkpointRef.current = null;
    setHasMore(true);
    setPosts([]);
    loadPosts(null);
  }, [targetUsername, loadPosts]);

  // Clean up observer on unmount
  useEffect(() => {
    return () => {
      if (observer.current) observer.current.disconnect();
    };
  }, []);

  // Update post author fields once user details arrive
  useEffect(() => {
    if (!user) return;
    setPosts((prevPosts) =>
      prevPosts.map((p) => {
        const isAuthor =
          p.username && targetUsername
            ? String(p.username).toLowerCase() ===
              String(targetUsername).toLowerCase()
            : true;

        if (isAuthor && (!p.name || p.name === "User" || !p.avatarUrl)) {
          return {
            ...p,
            name: userDisplayName || p.name,
            authorName: userDisplayName || p.authorName,
            avatarUrl: user?.avatarUrl || user?.avatar || p.avatarUrl,
            avatar: user?.avatarUrl || user?.avatar || p.avatar,
          };
        }
        return p;
      })
    );
  }, [user, targetUsername, userDisplayName]);

  // Infinite scroll callback ref (matching Home Feed)
  const lastPostElementRef = useCallback(
    (node) => {
      if (loading) return;
      if (observer.current) observer.current.disconnect();

      observer.current = new IntersectionObserver(
        (entries) => {
          if (entries[0].isIntersecting && hasMore && !isLoadingRef.current) {
            loadPosts(checkpointRef.current);
          }
        },
        {
          rootMargin: "250px",
        }
      );

      if (node) observer.current.observe(node);
    },
    [loading, hasMore, loadPosts]
  );

  // Post action handlers
  const handleLikePost = (postId) => {
    setPosts((prevPosts) =>
      prevPosts.map((post) => {
        if (post.postId !== postId) return post;
        const liked = !post.liked;
        return {
          ...post,
          liked,
          likeCount: Math.max(0, (post.likeCount || 0) + (liked ? 1 : -1)),
        };
      })
    );
    likePost(postId).catch((err) => console.error("Error liking post:", err));
  };

  const handleDeletePost = (postId) => {
    setPosts((prev) => prev.filter((p) => p.postId !== postId));
    showToast("Post deleted successfully!");
  };

  const handleUpdatePost = (updatedPost) => {
    setPosts((prev) =>
      prev.map((p) =>
        p.postId === updatedPost.postId ? { ...p, ...updatedPost } : p
      )
    );
    showToast("Post updated successfully!");
  };

  const handlePrivacyChange = (postId, privacy) => {
    setPosts((prev) =>
      prev.map((p) =>
        p.postId === postId ? { ...p, privacy, postPrivacy: privacy } : p
      )
    );
  };

  const handleHidePost = (postId) => {
    setPosts((prev) => prev.filter((p) => p.postId !== postId));
    showToast("Post hidden from your profile view.");
  };

  const handleOpenComments = (post) => {
    setSelectedPost(post);
    setCommentDialogOpen(true);
  };

  const handleCommentAdded = (postId) => {
    setPosts((prev) =>
      prev.map((p) =>
        p.postId === postId
          ? { ...p, commentCount: (p.commentCount || 0) + 1 }
          : p
      )
    );
  };

  const handleImageClick = (imgs, idx = 0) => {
    setPreviewImages(imgs);
    setCurrentImageIndex(idx);
    setPreviewOpen(true);
  };

  const handleCreatePost = (content, files, privacy) => {
    const tempId = `temp-${Date.now()}`;
    const optimisticPost = buildOptimisticPost(content, files, privacy);
    optimisticPost.postId = tempId;

    setPosts((prev) => [optimisticPost, ...prev]);
    setCreateDialogOpen(false);
    setNewPostContent("");
    setSelectedImages([]);

    createPost(content, files, privacy)
      .then((response) => {
        const realPost = normalizePost(
          response?.data?.result || response?.data
        );
        setPosts((prev) =>
          prev.map((p) =>
            p.postId === tempId ? { ...realPost, isMine: true, mine: true } : p
          )
        );
        showToast("Bài viết đã được đăng thành công!");
      })
      .catch((err) => {
        console.error("Create post error:", err);
        setPosts((prev) => prev.filter((p) => p.postId !== tempId));
        showToast("Đăng bài viết thất bại, vui lòng thử lại.", "error");
      });
  };

  return (
    <Box
      sx={{
        display: "flex",
        flexDirection: { xs: "column", md: "row" },
        gap: 2.5,
        alignItems: "flex-start",
        width: "100%",
      }}
    >
      {/* ── Cột trái: Thông tin Giới thiệu & Ảnh xem trước (Sidebar) ── */}
      <Box
        sx={{
          width: { xs: "100%", md: 360 },
          flexShrink: 0,
          display: "flex",
          flexDirection: "column",
          gap: 2,
        }}
      >
        <ProfileInfoCard
          userDetails={user}
          onEditClick={
            onEditProfile
              ? onEditProfile
              : isMe
              ? () => navigate("/profile")
              : undefined
          }
        />
        <ProfileSidebarPhotos
          userPosts={posts}
          onViewAll={onViewAllPhotos || (() => onNavigateTab?.(2))}
          onImageClick={handleImageClick}
        />
      </Box>

      {/* ── Cột phải: Feed Bài viết & Tạo bài viết ── */}
      <Box
        sx={{
          flex: 1,
          minWidth: 0,
          width: "100%",
          display: "flex",
          flexDirection: "column",
          gap: 2,
          "& .post-card": {
            maxWidth: "100% !important",
            width: "100% !important",
          },
        }}
      >
        {/* Card Tạo bài viết nếu là tài khoản chính chủ */}
        {isMe && (
          <Card
            sx={{
              borderRadius: 2.5,
              boxShadow: "0 1px 3px rgba(0,0,0,0.08)",
              border: "1px solid",
              borderColor: "divider",
              p: 2,
            }}
          >
            <DialogCreatePost
              open={createDialogOpen}
              onOpen={() => setCreateDialogOpen(true)}
              onClose={() => setCreateDialogOpen(false)}
              newPostContent={newPostContent}
              setNewPostContent={setNewPostContent}
              selectedImages={selectedImages}
              setSelectedImages={setSelectedImages}
              currentUser={currentUser || user}
              onPost={handleCreatePost}
            />
          </Card>
        )}

        <FeedList
          posts={posts}
          loading={loading}
          feedError={feedError}
          readPosts={[]}
          onLike={handleLikePost}
          onOpenComments={handleOpenComments}
          onImageClick={handleImageClick}
          lastPostElementRef={lastPostElementRef}
          onRetry={() => loadPosts(null)}
          onCreatePost={isMe ? () => setCreateDialogOpen(true) : undefined}
          onDeletePost={handleDeletePost}
          onUpdatePost={handleUpdatePost}
          onPrivacyChange={handlePrivacyChange}
          onHidePost={handleHidePost}
          fullWidth
        />
      </Box>

      {/* ── Dialog xem & bình luận bài viết ── */}
      <CommentDialog
        open={commentDialogOpen}
        onClose={() => setCommentDialogOpen(false)}
        selectedPost={selectedPost}
        onCommentAdded={handleCommentAdded}
        currentUser={currentUser}
      />

      {/* ── Dialog phóng to ảnh ── */}
      <ProfileImagePreviewDialog
        open={previewOpen}
        onClose={() => setPreviewOpen(false)}
        images={previewImages}
        currentIndex={currentImageIndex}
      />

      {/* ── Toast phản hồi thao tác ── */}
      <Snackbar
        open={snackbar.open}
        autoHideDuration={4000}
        onClose={() => setSnackbar((prev) => ({ ...prev, open: false }))}
      >
        <Alert severity={snackbar.severity} sx={{ width: "100%" }}>
          {snackbar.message}
        </Alert>
      </Snackbar>
    </Box>
  );
}
