import { Dialog, Box, Typography } from "@mui/material";

/**
 * Dialog xem ảnh full-screen (lightbox đơn giản).
 *
 * @param {boolean}  open         - Trạng thái mở/đóng dialog
 * @param {Function} onClose      - Callback đóng dialog
 * @param {string[]} images       - Danh sách URL ảnh
 * @param {number}   currentIndex - Index ảnh đang hiển thị
 */
export default function ProfileImagePreviewDialog({
  open,
  onClose,
  images,
  currentIndex,
}) {
  return (
    <Dialog
      open={open}
      onClose={onClose}
      maxWidth="md"
      fullWidth
      PaperProps={{
        sx: { backgroundColor: "black", color: "white", position: "relative" },
      }}
    >
      {images.length > 0 && (
        <Box
          sx={{
            display: "flex",
            flexDirection: "column",
            alignItems: "center",
            p: 2,
          }}
        >
          <Box
            component="img"
            src={images[currentIndex]}
            alt="Preview"
            sx={{
              width: "100%",
              height: "auto",
              maxHeight: "80vh",
              objectFit: "contain",
              borderRadius: 2,
            }}
          />
          <Typography variant="caption" sx={{ mt: 1, opacity: 0.7 }}>
            {currentIndex + 1} / {images.length}
          </Typography>
        </Box>
      )}
    </Dialog>
  );
}
