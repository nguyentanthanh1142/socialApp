import { Button, CircularProgress } from "@mui/material";
import PhotoCameraIcon from "@mui/icons-material/PhotoCamera";

/**
 * Button "Add cover photo" nằm trong coverActionSlot của ProfileCoverLayout.
 *
 * @param {boolean}  uploadingCover - Đang tải ảnh bìa hay không
 * @param {Function} onCoverClick   - Callback mở file picker ảnh bìa
 */
export default function ProfileCoverActionButton({ uploadingCover, onCoverClick }) {
  return (
    <Button
      variant="contained"
      onClick={onCoverClick}
      disabled={uploadingCover}
      startIcon={
        uploadingCover ? (
          <CircularProgress size={18} sx={{ color: "#000" }} />
        ) : (
          <PhotoCameraIcon sx={{ color: "#000 !important", fontSize: 20 }} />
        )
      }
      sx={{
        backgroundColor: "#ffffff !important",
        color: "#050505 !important",
        textTransform: "none",
        fontWeight: 600,
        fontSize: "0.875rem",
        borderRadius: 2,
        px: 1.75,
        py: 0.75,
        boxShadow: "0 1px 3px rgba(0,0,0,0.2)",
        "&:hover": {
          backgroundColor: "#f2f2f2 !important",
          boxShadow: "0 2px 5px rgba(0,0,0,0.25)",
        },
      }}
    >
      {uploadingCover ? "Đang tải lên..." : "Add cover photo"}
    </Button>
  );
}
