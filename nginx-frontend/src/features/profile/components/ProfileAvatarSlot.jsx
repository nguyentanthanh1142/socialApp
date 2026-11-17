import { Box, Avatar, CircularProgress, Tooltip } from "@mui/material";
import PhotoCameraIcon from "@mui/icons-material/PhotoCamera";

/**
 * Slot avatar trong ProfileCoverLayout — avatar tròn có overlay camera và spinner khi upload.
 *
 * @param {string}   avatarUrl    - URL ảnh đại diện
 * @param {string}   firstName    - Tên (dùng fallback chữ cái)
 * @param {string}   lastName     - Họ (dùng fallback chữ cái)
 * @param {boolean}  uploading    - Đang tải ảnh lên hay không
 * @param {Function} onAvatarClick - Callback mở file picker
 */
export default function ProfileAvatarSlot({
  avatarUrl,
  firstName,
  lastName,
  uploading,
  onAvatarClick,
}) {
  return (
    <Tooltip title="Click to change avatar">
      <Box sx={{ position: "relative" }}>
        <Avatar
          src={avatarUrl}
          sx={{
            width: { xs: 128, sm: 152, md: 168 },
            height: { xs: 128, sm: 152, md: 168 },
            fontSize: { xs: 40, md: 52 },
            bgcolor: "action.hover",
            border: "4px solid",
            borderColor: "background.paper",
            boxShadow: 2,
            cursor: "pointer",
            "&:hover": { opacity: 0.92 },
          }}
          onClick={onAvatarClick}
        >
          {firstName?.[0]}
          {lastName?.[0]}
        </Avatar>

        {/* Camera icon overlay */}
        <Box
          onClick={onAvatarClick}
          sx={{
            position: "absolute",
            bottom: 8,
            right: 8,
            backgroundColor: "#f0f2f5",
            borderRadius: "50%",
            p: 1,
            boxShadow: 1,
            cursor: "pointer",
            "&:hover": { backgroundColor: "#e4e6eb" },
          }}
        >
          <PhotoCameraIcon sx={{ color: "#333", fontSize: 20 }} />
        </Box>

        {/* Upload spinner */}
        {uploading && (
          <Box
            sx={{
              position: "absolute",
              inset: 0,
              display: "flex",
              alignItems: "center",
              justifyContent: "center",
              borderRadius: "50%",
              backgroundColor: "rgba(0, 0, 0, 0.4)",
            }}
          >
            <CircularProgress size={36} sx={{ color: "white" }} />
          </Box>
        )}
      </Box>
    </Tooltip>
  );
}
