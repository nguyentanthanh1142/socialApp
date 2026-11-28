import { useState, useEffect, useCallback, useContext } from "react";
import { useNavigate } from "react-router-dom";
import {
  Box,
  Container,
  CircularProgress,
  Typography,
  Alert,
  Snackbar,
  Button,
} from "@mui/material";
import ArticleIcon from "@mui/icons-material/Article";
import PeopleIcon from "@mui/icons-material/People";
import CollectionsIcon from "@mui/icons-material/Collections";
import EditIcon from "@mui/icons-material/Edit";

import ProfileHeader from "../components/ProfileHeader";
import ProfileTabs from "../components/ProfileTabs";
import ProfilePosts from "../components/ProfilePosts";
import ProfileFriends from "../components/ProfileFriends";
import ProfilePhotos from "../components/ProfilePhotos";
import ProfileEditTab from "../components/ProfileEditTab";
import ImageCropModal from "../components/ImageCropModal";

import { getMyInfo } from "../services/userService";
import { isAuthenticated, logOut } from "@/features/auth/services/authenticationService";
import Scene from "@/components/Scene";
import { useUser } from "@/providers/UserProvider";
import { AuthContext } from "@/context/AuthContext";
import usePageTitle from "@/hooks/usePageTitle";
import useProfileMediaUpload from "../hooks/useProfileMediaUpload";

export default function MyProfile() {
  const navigate = useNavigate();
  const { logout } = useContext(AuthContext);
  const { refreshUser } = useUser();

  const [tab, setTab] = useState(0);
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [snackbar, setSnackbar] = useState({
    open: false,
    message: "",
    severity: "success",
  });

  const showToast = (message, severity = "success") => {
    setSnackbar({ open: true, message, severity });
  };

  const handleSnackbarClose = (event, reason) => {
    if (reason === "clickaway") return;
    setSnackbar((prev) => ({ ...prev, open: false }));
  };

  const {
    fileInputRef,
    coverFileInputRef,
    uploading,
    uploadingCover,
    cropModalOpen,
    imgSrcForCrop,
    cropAspectRate,
    setCropModalOpen,
    handleAvatarClick,
    handleCoverClick,
    handleFileSelect,
    handleCoverSelect,
    handleCropComplete,
  } = useProfileMediaUpload({
    onUserUpdated: (fields) => {
      setUser((prev) => ({ ...prev, ...fields }));
      refreshUser();
    },
    showToast,
  });

  const profileTitle = loading
    ? "Loading Profile..."
    : user
      ? [user.firstName || user.firstname, user.lastName || user.lastname]
        .filter(Boolean)
        .join(" ")
        .trim() ||
      user.username ||
      "Profile"
      : "Profile";

  usePageTitle(profileTitle);

  const fetchProfile = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const response = await getMyInfo();
      const data = response?.data?.result || response?.data || null;
      setUser(data);
    } catch (err) {
      if (err?.response?.status === 401) {
        if (typeof logout === "function") logout();
        else logOut();
        navigate("/login");
      } else {
        setError(err?.response?.data?.message || "Unable to load your profile right now.");
        setUser(null);
      }
    } finally {
      setLoading(false);
    }
  }, [logout, navigate]);

  useEffect(() => {
    if (!isAuthenticated()) {
      navigate("/login");
    } else {
      fetchProfile();
    }
  }, [fetchProfile, navigate]);

  const profileTabs = [
    { label: "My Posts", icon: <ArticleIcon /> },
    { label: "Friends", icon: <PeopleIcon /> },
    { label: "Photos", icon: <CollectionsIcon /> },
    { label: "Edit Profile", icon: <EditIcon /> },
  ];

  return (
    <Scene hideSideMenu>
      <Snackbar
        open={snackbar.open}
        autoHideDuration={4000}
        onClose={handleSnackbarClose}
        anchorOrigin={{ vertical: "top", horizontal: "right" }}
      >
        <Alert onClose={handleSnackbarClose} severity={snackbar.severity} sx={{ width: "100%" }}>
          {snackbar.message}
        </Alert>
      </Snackbar>

      <Container
        maxWidth="lg"
        disableGutters
        sx={{ mt: { xs: 0, sm: 2 }, mb: 4, px: { xs: 0, sm: 2 } }}
      >
        {loading ? (
          <Box sx={{ display: "flex", justifyContent: "center", py: 8 }}>
            <CircularProgress />
          </Box>
        ) : error ? (
          <Box sx={{ maxWidth: 500, width: "100%", mx: "auto", mt: 5 }}>
            <Alert
              severity="warning"
              action={
                <Button color="inherit" size="small" onClick={fetchProfile}>
                  Retry
                </Button>
              }
            >
              {error}
            </Alert>
          </Box>
        ) : !user ? (
          <Typography color="text.secondary">User not found</Typography>
        ) : (
          <>
            <ProfileHeader
              user={user}
              onAvatarClick={handleAvatarClick}
              onCoverClick={handleCoverClick}
              uploading={uploading}
              uploadingCover={uploadingCover}
              onEditProfileClick={() => setTab(3)}
            />
            <ProfileTabs tab={tab} setTab={setTab} tabs={profileTabs} />
            <Box sx={{ mt: 3 }}>
              <Box sx={{ display: tab === 0 ? "block" : "none" }}>
                <ProfilePosts
                  user={user}
                  onNavigateTab={setTab}
                  onEditProfile={() => setTab(3)}
                  onViewAllPhotos={() => setTab(2)}
                />
              </Box>
              <Box sx={{ display: tab === 1 ? "block" : "none" }}>
                {tab === 1 && <ProfileFriends user={user} />}
              </Box>
              <Box sx={{ display: tab === 2 ? "block" : "none" }}>
                {tab === 2 && <ProfilePhotos user={user} />}
              </Box>
              <Box sx={{ display: tab === 3 ? "block" : "none" }}>
                {tab === 3 && (
                  <ProfileEditTab
                    user={user}
                    onUserUpdated={(updatedUser) => {
                      setUser((prev) => ({ ...prev, ...updatedUser }));
                      refreshUser();
                      showToast("Profile updated successfully!");
                    }}
                  />
                )}
              </Box>
            </Box>
          </>
        )}
      </Container>

      <input
        type="file"
        accept="image/*"
        ref={fileInputRef}
        style={{ display: "none" }}
        onChange={handleFileSelect}
      />
      <input
        type="file"
        accept="image/*"
        ref={coverFileInputRef}
        style={{ display: "none" }}
        onChange={handleCoverSelect}
      />

      <ImageCropModal
        isOpen={cropModalOpen}
        onClose={() => setCropModalOpen(false)}
        imageSrc={imgSrcForCrop}
        aspectRate={cropAspectRate}
        onCropComplete={handleCropComplete}
      />
    </Scene>
  );
}
