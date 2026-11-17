import { useEffect, useState, useRef, useCallback, useContext } from "react";
import { useNavigate } from "react-router-dom";
import dayjs from "dayjs";
import {
  getMyInfo,
  updateProfile,
  uploadAvatar,
  uploadCover,
} from "../services/userService";
import { getMyPosts, likePost, createPost } from "@/features/feed/services/postService";
import { isAuthenticated, logOut } from "@/features/auth/services/authenticationService";
import useInfiniteScroll from "@/shared/hooks/useInfiniteScroll";
import { useUser } from "@/providers/UserProvider";
import { AuthContext } from "@/context/AuthContext";
import usePageTitle from "@/hooks/usePageTitle";
import { getAvatarUrl } from "@/utils/avatarUtils";
import { formatRelativeTime, parseValidDate } from "@/utils/dateUtils";

/**
 * Custom hook that encapsulates all state, refs, and business logic for the Profile page.
 * The Profile page component becomes a pure layout/orchestration layer.
 */
export default function useProfileData() {
  const navigate = useNavigate();
  const { currentUser, refreshUser } = useUser();
  const { logout } = useContext(AuthContext);

  // ── Create post dialog ──────────────────────────────────────────────────────
  const [createDialogOpen, setCreateDialogOpen] = useState(false);
  const [newPostContent, setNewPostContent] = useState("");
  const [selectedImages, setSelectedImages] = useState([]);

  // ── User info form state ────────────────────────────────────────────────────
  const [userDetails, setUserDetails] = useState(null);
  const [firstname, setFirstName] = useState("");
  const [lastname, setLastName] = useState("");
  const [email, setEmail] = useState("");
  const [city, setCity] = useState("");
  const [birthday, setDob] = useState(null);

  // ── Snackbar ────────────────────────────────────────────────────────────────
  const [snackbarOpen, setSnackbarOpen] = useState(false);
  const [snackbarMessage, setSnackbarMessage] = useState("");
  const [snackbarSeverity, setSnackbarSeverity] = useState("success");

  // ── Loading flags ───────────────────────────────────────────────────────────
  const [uploading, setUploading] = useState(false);
  const [uploadingCover, setUploadingCover] = useState(false);
  const [loading, setLoading] = useState(true);
  const [updateLoading, setUpdateLoading] = useState(false);

  // ── Page title ──────────────────────────────────────────────────────────────
  const profileTitle = loading
    ? "Loading Profile..."
    : userDetails
      ? [userDetails.firstName || userDetails.firstname, userDetails.lastName || userDetails.lastname]
          .filter(Boolean)
          .join(" ")
          .trim() ||
        userDetails.username ||
        "Profile"
      : "Profile";

  usePageTitle(profileTitle);

  // ── UI state ────────────────────────────────────────────────────────────────
  const [profileError, setProfileError] = useState(null);
  const [tabValue, setTabValue] = useState(0);

  // ── File input refs ─────────────────────────────────────────────────────────
  const fileInputRef = useRef(null);
  const coverFileInputRef = useRef(null);

  // ── Posts & infinite scroll ─────────────────────────────────────────────────
  const [userPosts, setUserPosts] = useState([]);
  const [page, setPage] = useState(1);
  const [hasNextPage, setHasNextPage] = useState(true);
  const [isFetching, setIsFetching] = useState(false);

  // ── Comment dialog & image preview ──────────────────────────────────────────
  const [commentDialogOpen, setCommentDialogOpen] = useState(false);
  const [selectedPost, setSelectedPost] = useState(null);
  const [previewOpen, setPreviewOpen] = useState(false);
  const [previewImages, setPreviewImages] = useState([]);
  const [currentImageIndex, setCurrentImageIndex] = useState(0);

  // ── Image crop ──────────────────────────────────────────────────────────────
  const [cropModalOpen, setCropModalOpen] = useState(false);
  const [imgSrcForCrop, setImgSrcForCrop] = useState("");
  const [cropAspectRate, setCropAspectRate] = useState(1);
  const [pendingUploadType, setPendingUploadType] = useState(null);

  // ── normalizePost ───────────────────────────────────────────────────────────
  const normalizePost = useCallback(
    (post) => {
      const images =
        post.images || post.files?.map((file) => file.url).filter(Boolean) || [];
      const displayName =
        post.name ||
        post.authorName ||
        [userDetails?.firstname, userDetails?.lastname].filter(Boolean).join(" ") ||
        userDetails?.username ||
        "User";
      const userAvatar = getAvatarUrl(
        post.avatarUrl || post.avatar || userDetails?.avatar,
        post.gender || userDetails?.gender
      );

      const rawCreated =
        post.createdDate || post.createDate || post.createdAt || new Date().toISOString();
      const parsed = parseValidDate(rawCreated);
      const createdDate = parsed ? parsed.toISOString() : new Date().toISOString();

      return {
        ...post,
        postId: post.postId ?? post.id,
        name: displayName,
        authorName: displayName,
        avatarUrl: userAvatar,
        avatar: userAvatar,
        createdDate,
        timestamp: formatRelativeTime(rawCreated),
        images,
        files: post.files?.length ? post.files : images.map((url) => ({ url })),
        likeCount: post.likeCount ?? post.likesCount ?? 0,
        commentCount: post.commentCount ?? (post.comments ? post.comments.length : 0),
        liked: Boolean(post.liked || post.isLiked),
        privacy: post.privacy || "PUBLIC",
        actions: post.actions || ["EDIT", "DELETE", "SAVE", "SHARE"],
      };
    },
    [userDetails]
  );

  // ── Pagination ──────────────────────────────────────────────────────────────
  const fetchNextPage = async () => {
    if (isFetching || !hasNextPage) return;
    setIsFetching(true);

    try {
      const nextPageNum = page + 1;
      const res = await getMyPosts(nextPageNum);
      const resData = res?.data?.result || res?.result || res?.data || [];
      const incomingPosts = Array.isArray(resData) ? resData : resData?.data || [];

      if (incomingPosts.length > 0) {
        setUserPosts((prev) => {
          const existingIds = new Set(prev.map((p) => p.postId));
          return [
            ...prev,
            ...incomingPosts.map(normalizePost).filter((p) => !existingIds.has(p.postId)),
          ];
        });
        setPage(nextPageNum);
        if (incomingPosts.length < 10) setHasNextPage(false);
      } else {
        setHasNextPage(false);
      }
    } catch (err) {
      console.warn("Failed to load more user posts:", err);
      setHasNextPage(false);
    } finally {
      setIsFetching(false);
    }
  };

  const { lastElementRef } = useInfiniteScroll({ hasNextPage, isFetching, fetchNextPage });

  // ── Data fetching ───────────────────────────────────────────────────────────
  const getUserDetails = async () => {
    try {
      setLoading(true);
      setProfileError(null);
      const response = await getMyInfo();
      const data = response.data;
      const result = data.result || data;

      setUserDetails(result);
      setFirstName(result.firstname || "");
      setLastName(result.lastname || "");
      setEmail(result.email || "");
      setCity(result.city || "");
      setDob(result.birthday ? dayjs(result.birthday) : null);

      // Load first page of posts
      try {
        const postRes = await getMyPosts(1);
        console.log(postRes.data.result.data);
        const postData = postRes?.data?.result || postRes?.result || postRes?.data || [];
        const initialPosts = Array.isArray(postData) ? postData : postData?.data || [];
        setUserPosts(initialPosts.map(normalizePost));
        setHasNextPage(initialPosts.length >= 10);
      } catch (postErr) {
        console.warn("Error loading user posts:", postErr);
        setUserPosts([]);
        setHasNextPage(false);
      }
    } catch (error) {
      if (error.response?.status === 401) {
        if (typeof logout === "function") {
          logout();
        } else {
          logOut();
        }
        navigate("/login");
      } else {
        console.error("Error loading profile:", error);
        setProfileError("Unable to load your profile right now.");
      }
    } finally {
      setLoading(false);
    }
  };

  // ── Post handlers ───────────────────────────────────────────────────────────
  const handleLikePost = (postId) => {
    setUserPosts((posts) =>
      posts.map((post) => {
        if (post.postId !== postId) return post;
        const newLiked = !post.liked;
        return {
          ...post,
          liked: newLiked,
          likeCount: Math.max(0, (post.likeCount || 0) + (newLiked ? 1 : -1)),
        };
      })
    );
    likePost(postId).catch((err) => console.error("Error liking post:", err));
  };

  const handleCreatePost = (content, files, privacy) => {
    const tempId = `temp-${Date.now()}`;
    const optimisticPost = normalizePost({
      postId: tempId,
      content,
      privacy: privacy || "PUBLIC",
      files: files?.map((f) => ({
        url: f instanceof File ? URL.createObjectURL(f) : f.preview || f.url || "",
        type: f?.type?.startsWith("video/") ? "video" : "image",
      })),
      images: files
        ?.filter((f) => !f?.type?.startsWith("video/"))
        ?.map((f) => (f instanceof File ? URL.createObjectURL(f) : f.preview || f.url || "")),
      createdDate: new Date().toISOString(),
      likeCount: 0,
      commentCount: 0,
      liked: false,
    });

    setUserPosts((prev) => [optimisticPost, ...prev]);
    setCreateDialogOpen(false);

    createPost(content, files, privacy)
      .then((response) => {
        const realPost = normalizePost(response?.data?.result || response?.data);
        setUserPosts((prev) => prev.map((p) => (p.postId === tempId ? realPost : p)));
        setSnackbarMessage("Bài viết đã được đăng thành công!");
        setSnackbarSeverity("success");
        setSnackbarOpen(true);
      })
      .catch((err) => {
        console.error("Create post error:", err);
        setUserPosts((prev) => prev.filter((p) => p.postId !== tempId));
        setSnackbarMessage("Đăng bài viết thất bại, vui lòng thử lại.");
        setSnackbarSeverity("error");
        setSnackbarOpen(true);
      });
  };

  const handleDeletePost = (postId) => {
    setUserPosts((prev) => prev.filter((p) => p.postId !== postId));
  };

  const handleUpdatePost = (updatedPost) => {
    setUserPosts((prev) =>
      prev.map((p) => (p.postId === updatedPost.postId ? { ...p, ...updatedPost } : p))
    );
  };

  const handlePrivacyChange = (postId, privacy) => {
    setUserPosts((prev) =>
      prev.map((p) => (p.postId === postId ? { ...p, privacy } : p))
    );
  };

  const handleOpenComments = (post) => {
    setSelectedPost(post);
    setCommentDialogOpen(true);
  };

  const handleCommentAdded = (postId) => {
    setUserPosts((prevPosts) =>
      prevPosts.map((p) =>
        p.postId === postId ? { ...p, commentCount: (p.commentCount || 0) + 1 } : p
      )
    );
  };

  const handleImageClick = (imgs, idx = 0) => {
    const list = Array.isArray(imgs) ? imgs : [imgs];
    setPreviewImages(list);
    setCurrentImageIndex(idx);
    setPreviewOpen(true);
  };

  // ── Profile update ──────────────────────────────────────────────────────────
  const handleUpdate = async () => {
    setUpdateLoading(true);
    try {
      const profileData = {
        firstname,
        lastname,
        email,
        city,
        birthday: birthday ? birthday.format("YYYY-MM-DD") : null,
      };
      await updateProfile(profileData);
      setUserDetails((prev) => ({ ...prev, ...profileData }));
      refreshUser();
      setSnackbarMessage("Profile updated successfully!");
      setSnackbarSeverity("success");
      setSnackbarOpen(true);
    } catch (error) {
      console.error("Error updating profile:", error);
      setSnackbarMessage("Update failed. Please try again.");
      setSnackbarSeverity("error");
      setSnackbarOpen(true);
    } finally {
      setUpdateLoading(false);
    }
  };

  // ── Avatar / Cover upload ───────────────────────────────────────────────────
  const handleAvatarClick = () => fileInputRef.current?.click();

  const handleFileSelect = async (event) => {
    const file = event.target.files[0];
    if (!file) return;

    if (!file.type.match("image.*")) {
      setSnackbarMessage("Please select a valid image file.");
      setSnackbarSeverity("error");
      setSnackbarOpen(true);
      return;
    }

    setPendingUploadType("AVATAR");
    setCropAspectRate(1); // 1:1 for avatar
    const reader = new FileReader();
    reader.onload = () => {
      setImgSrcForCrop(reader.result);
      setCropModalOpen(true);
    };
    reader.readAsDataURL(file);
    event.target.value = "";
  };

  const handleCoverClick = () => coverFileInputRef.current?.click();

  const handleCoverSelect = async (event) => {
    const file = event.target.files?.[0];
    if (!file) return;

    if (!file.type.match("image.*")) {
      setSnackbarMessage("Please select a valid image file.");
      setSnackbarSeverity("error");
      setSnackbarOpen(true);
      return;
    }

    setPendingUploadType("COVER");
    setCropAspectRate(16 / 9);
    const reader = new FileReader();
    reader.onload = () => {
      setImgSrcForCrop(reader.result);
      setCropModalOpen(true);
    };
    reader.readAsDataURL(file);
    event.target.value = "";
  };

  const handleCropComplete = async (croppedFile) => {
    const formData = new FormData();
    formData.append("file", croppedFile);

    if (pendingUploadType === "AVATAR") {
      try {
        setUploading(true);
        const response = await uploadAvatar(formData);
        const imageUrl = response.data?.result?.avatarUrl || response.data?.result;
        setUserDetails((prev) => ({ ...prev, avatar: imageUrl, avatarUrl: imageUrl }));
        refreshUser();
        setSnackbarMessage("Avatar updated successfully!");
        setSnackbarSeverity("success");
        setSnackbarOpen(true);
      } catch (error) {
        console.error("Error uploading avatar:", error);
        setSnackbarMessage("Failed to upload image. Please try again.");
        setSnackbarSeverity("error");
        setSnackbarOpen(true);
      } finally {
        setUploading(false);
      }
    } else if (pendingUploadType === "COVER") {
      try {
        setUploadingCover(true);
        const response = await uploadCover(formData);
        const newCoverUrl = response.data?.result?.coverUrl || response.data?.result;
        setUserDetails((prev) => ({ ...prev, coverUrl: newCoverUrl }));
        refreshUser();
        setSnackbarMessage("Cover photo updated successfully!");
        setSnackbarSeverity("success");
        setSnackbarOpen(true);
      } catch (error) {
        console.error("Error uploading cover photo:", error);
        setSnackbarMessage("Failed to upload cover photo. Please try again.");
        setSnackbarSeverity("error");
        setSnackbarOpen(true);
      } finally {
        setUploadingCover(false);
      }
    }
  };

  // ── Misc handlers ───────────────────────────────────────────────────────────
  const handleSnackbarClose = (event, reason) => {
    if (reason === "clickaway") return;
    setSnackbarOpen(false);
  };

  const handleTabChange = (event, newValue) => setTabValue(newValue);

  // ── Auth guard ──────────────────────────────────────────────────────────────
  useEffect(() => {
    if (!isAuthenticated()) {
      navigate("/login");
    } else {
      getUserDetails();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [navigate]);

  // ── Return API ──────────────────────────────────────────────────────────────
  return {
    // user
    currentUser,
    userDetails,
    loading,
    profileError,
    // form fields
    firstname, setFirstName,
    lastname, setLastName,
    email, setEmail,
    city, setCity,
    birthday, setDob,
    // upload states
    uploading,
    uploadingCover,
    updateLoading,
    // posts
    userPosts,
    isFetching,
    hasNextPage,
    lastElementRef,
    // tabs
    tabValue,
    setTabValue,
    // snackbar
    snackbarOpen,
    snackbarMessage,
    snackbarSeverity,
    // create post dialog
    createDialogOpen, setCreateDialogOpen,
    newPostContent, setNewPostContent,
    selectedImages, setSelectedImages,
    // comment dialog
    commentDialogOpen, setCommentDialogOpen,
    selectedPost,
    // image preview
    previewOpen, setPreviewOpen,
    previewImages,
    currentImageIndex,
    // image crop
    cropModalOpen, setCropModalOpen,
    imgSrcForCrop,
    cropAspectRate,
    // refs
    fileInputRef,
    coverFileInputRef,
    // handlers
    getUserDetails,
    handleLikePost,
    handleCreatePost,
    handleDeletePost,
    handleUpdatePost,
    handlePrivacyChange,
    handleOpenComments,
    handleCommentAdded,
    handleImageClick,
    handleUpdate,
    handleAvatarClick,
    handleFileSelect,
    handleCoverClick,
    handleCoverSelect,
    handleCropComplete,
    handleSnackbarClose,
    handleTabChange,
  };
}
