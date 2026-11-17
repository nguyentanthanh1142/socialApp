import React, { useState, useRef } from "react";
import {
  Box,
  Avatar,
  TextField,
  IconButton,
  Tooltip,
  Typography,
  CircularProgress,
  Button,
} from "@mui/material";
import PhotoCameraOutlinedIcon from "@mui/icons-material/PhotoCameraOutlined";
import SendRoundedIcon from "@mui/icons-material/SendRounded";
import CloseRoundedIcon from "@mui/icons-material/CloseRounded";
import { getAvatarUrl } from "@/utils/avatarUtils";

/**
 * Reusable Comment Input component supporting text and exactly 1 image OR 1 video.
 *
 * @param {object}   currentUser - Logged-in user information
 * @param {Function} onSubmit    - ({ content: string, file: File|null }) => Promise<void>|void
 * @param {string}   placeholder - Placeholder text
 * @param {boolean}  autoFocus   - Whether to auto focus text field
 * @param {Function} onCancel    - Optional cancel callback (used for replies)
 * @param {boolean}  isSubmitting - Loading state flag
 * @param {boolean}  compact     - Compact layout for nested replies
 */
export default function CommentInput({
  currentUser,
  onSubmit,
  placeholder = "Viết bình luận...",
  autoFocus = false,
  onCancel,
  isSubmitting = false,
  compact = false,
}) {
  const [content, setContent] = useState("");
  const [selectedFile, setSelectedFile] = useState(null);
  const [filePreview, setFilePreview] = useState(null);
  const [fileType, setFileType] = useState(null); // "image" | "video"
  const [errorMessage, setErrorMessage] = useState("");

  const fileInputRef = useRef(null);
  const textInputRef = useRef(null);

  const avatarUrl = getAvatarUrl(
    currentUser?.avatarUrl || currentUser?.avatar,
    currentUser?.gender
  );

  const handleFileSelect = (e) => {
    const file = e.target.files?.[0];
    if (!file) return;

    setErrorMessage("");

    const isImage = file.type.startsWith("image/");
    const isVideo = file.type.startsWith("video/");

    if (!isImage && !isVideo) {
      setErrorMessage("Chỉ cho phép tải lên 1 file hình ảnh hoặc video.");
      return;
    }

    // Video size validation: max 25MB (as enforced by backend ErrorCode.VIDEO_TOO_LARGE)
    if (isVideo && file.size > 25 * 1024 * 1024) {
      setErrorMessage("Dung lượng video không được vượt quá 25MB.");
      return;
    }

    // Image size validation: max 15MB
    if (isImage && file.size > 15 * 1024 * 1024) {
      setErrorMessage("Dung lượng ảnh không được vượt quá 15MB.");
      return;
    }

    // Clean up previous preview url if any
    if (filePreview) {
      URL.revokeObjectURL(filePreview);
    }

    setSelectedFile(file);
    setFileType(isVideo ? "video" : "image");
    setFilePreview(URL.createObjectURL(file));

    // Reset input value so same file can be selected again if removed
    e.target.value = "";
  };

  const handleRemoveFile = () => {
    if (filePreview) {
      URL.revokeObjectURL(filePreview);
    }
    setSelectedFile(null);
    setFilePreview(null);
    setFileType(null);
    setErrorMessage("");
  };

  const handleSend = async (e) => {
    if (e) e.preventDefault();
    const trimmed = content.trim();
    if (!trimmed && !selectedFile) return;
    if (isSubmitting) return;

    try {
      await onSubmit({
        content: trimmed,
        file: selectedFile,
      });

      // Clear input on success
      setContent("");
      handleRemoveFile();
    } catch (err) {
      console.error("Error submitting comment:", err);
    }
  };

  const handleKeyDown = (e) => {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      handleSend();
    }
  };

  const canSubmit = (Boolean(content.trim()) || Boolean(selectedFile)) && !isSubmitting;

  return (
    <Box sx={{ display: "flex", gap: 1.25, alignItems: "flex-start", width: "100%" }}>
      <Avatar
        src={avatarUrl}
        alt={currentUser?.name || "You"}
        sx={{
          width: compact ? 28 : 36,
          height: compact ? 28 : 36,
          mt: 0.5,
          flexShrink: 0,
        }}
      >
        {(currentUser?.name || "U")[0]}
      </Avatar>

      <Box sx={{ flex: 1, minWidth: 0 }}>
        {/* Hidden File Input (strictly accepts only single image or video) */}
        <input
          type="file"
          ref={fileInputRef}
          accept="image/*,video/*"
          multiple={false}
          style={{ display: "none" }}
          onChange={handleFileSelect}
        />

        {/* Selected Media Preview (Display only 1 image or video before upload) */}
        {selectedFile && (
          <Box
            sx={{
              display: "inline-flex",
              alignItems: "center",
              gap: 1.25,
              p: 0.75,
              pr: 3.5,
              mb: 1,
              bgcolor: "grey.100",
              borderRadius: 2,
              position: "relative",
              border: "1px solid",
              borderColor: "divider",
              maxWidth: "100%",
            }}
          >
            {fileType === "image" ? (
              <Box
                component="img"
                src={filePreview}
                alt="Selected preview"
                sx={{
                  width: compact ? 48 : 56,
                  height: compact ? 48 : 56,
                  borderRadius: 1.5,
                  objectFit: "cover",
                }}
              />
            ) : (
              <Box
                component="video"
                src={filePreview}
                sx={{
                  width: compact ? 64 : 76,
                  height: compact ? 48 : 56,
                  borderRadius: 1.5,
                  bgcolor: "black",
                  objectFit: "cover",
                }}
              />
            )}

            <Box sx={{ minWidth: 0, overflow: "hidden" }}>
              <Typography variant="caption" fontWeight={600} noWrap display="block">
                {selectedFile.name}
              </Typography>
              <Typography variant="caption" color="text.secondary">
                {fileType === "video" ? "Video" : "Hình ảnh"} •{" "}
                {(selectedFile.size / (1024 * 1024)).toFixed(1)} MB
              </Typography>
            </Box>

            <Tooltip title="Xóa file đã chọn">
              <IconButton
                size="small"
                onClick={handleRemoveFile}
                sx={{
                  position: "absolute",
                  top: -6,
                  right: -6,
                  bgcolor: "error.main",
                  color: "white",
                  width: 20,
                  height: 20,
                  "&:hover": { bgcolor: "error.dark" },
                }}
              >
                <CloseRoundedIcon sx={{ fontSize: 13 }} />
              </IconButton>
            </Tooltip>
          </Box>
        )}

        {/* Error message */}
        {errorMessage && (
          <Typography variant="caption" color="error" sx={{ display: "block", mb: 0.5 }}>
            {errorMessage}
          </Typography>
        )}

        {/* Input area */}
        <Box
          sx={{
            display: "flex",
            alignItems: "flex-end",
            bgcolor: "#f0f2f5",
            borderRadius: 3,
            px: 1.5,
            py: 0.5,
            border: "1px solid transparent",
            "&:focus-within": {
              borderColor: "primary.main",
              bgcolor: "background.paper",
              boxShadow: "0 0 0 1px rgba(24, 119, 242, 0.2)",
            },
          }}
        >
          <TextField
            inputRef={textInputRef}
            fullWidth
            multiline
            minRows={1}
            maxRows={4}
            value={content}
            onChange={(e) => setContent(e.target.value)}
            onKeyDown={handleKeyDown}
            placeholder={placeholder}
            autoFocus={autoFocus}
            variant="standard"
            InputProps={{
              disableUnderline: true,
              sx: {
                fontSize: compact ? "0.85rem" : "0.92rem",
                lineHeight: 1.4,
                py: 0.5,
              },
            }}
          />

          <Box sx={{ display: "flex", alignItems: "center", gap: 0.5, ml: 1, pb: 0.25 }}>
            {/* Attach Media button */}
            <Tooltip title={selectedFile ? "Đổi ảnh/video khác (chỉ 1 file)" : "Đính kèm 1 ảnh hoặc video"}>
              <IconButton
                size="small"
                onClick={() => fileInputRef.current?.click()}
                color={selectedFile ? "primary" : "default"}
                sx={{ p: 0.75 }}
              >
                <PhotoCameraOutlinedIcon fontSize="small" />
              </IconButton>
            </Tooltip>

            {/* Send button */}
            <Tooltip title="Gửi (Enter)">
              <span>
                <IconButton
                  size="small"
                  onClick={handleSend}
                  disabled={!canSubmit}
                  color="primary"
                  sx={{
                    p: 0.75,
                    bgcolor: canSubmit ? "primary.main" : "transparent",
                    color: canSubmit ? "white !important" : "text.disabled",
                    "&:hover": {
                      bgcolor: canSubmit ? "primary.dark" : "transparent",
                    },
                  }}
                >
                  {isSubmitting ? (
                    <CircularProgress size={16} color="inherit" />
                  ) : (
                    <SendRoundedIcon fontSize="small" />
                  )}
                </IconButton>
              </span>
            </Tooltip>
          </Box>
        </Box>

        {/* Cancel button if provided (for replies) */}
        {onCancel && (
          <Box sx={{ display: "flex", justifyContent: "flex-end", mt: 0.5 }}>
            <Button
              size="small"
              onClick={onCancel}
              sx={{ textTransform: "none", fontSize: "0.78rem", color: "text.secondary" }}
            >
              Hủy
            </Button>
          </Box>
        )}
      </Box>
    </Box>
  );
}

