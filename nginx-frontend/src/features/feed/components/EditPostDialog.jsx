import React, { useState, useEffect, useRef } from "react";
import {
  Dialog,
  DialogTitle,
  DialogContent,
  DialogActions,
  Button,
  TextField,
  Avatar,
  Box,
  Typography,
  IconButton,
  CircularProgress,
  Stack,
  Tooltip,
} from "@mui/material";
import DeleteOutlineIcon from "@mui/icons-material/DeleteOutline";
import EditIcon from "@mui/icons-material/Edit";
import PostPrivacySelector from "./PostPrivacySelector";
import { ImageCropModal } from "@/components/index";

const VIDEO_REGEX = /\.(mp4|webm|ogg|mov)(\?.*)?$/i;

export default function EditPostDialog({
  open,
  post,
  loading = false,
  onClose,
  onSave,
}) {
  const [content, setContent] = useState("");
  const [privacy, setPrivacy] = useState("PUBLIC");
  const [mediaList, setMediaList] = useState([]);

  // States hỗ trợ Crop ảnh khi Add hoặc Edit ảnh trong bài viết
  const [cropModalOpen, setCropModalOpen] = useState(false);
  const [imgSrcForCrop, setImgSrcForCrop] = useState("");
  const [editingIndex, setEditingIndex] = useState(null);
  const [initialCrop, setInitialCrop] = useState(undefined);

  // Ref guard đồng bộ (state bị stale trong cùng closure nên không chặn được gọi 2 lần)
  const cropHandledRef = useRef(false);
  const addingImageRef = useRef(false);
  const tempOriginalFileRef = useRef(null);

  useEffect(() => {
    if (post && open) {
      setContent(post.content || "");
      setPrivacy(post.privacy || "PUBLIC");

      let initialMedia = [];
      if (post.files && Array.isArray(post.files) && post.files.length > 0) {
        initialMedia = post.files
          .map((file, idx) => {
            if (typeof file === "string") {
              const isVid = VIDEO_REGEX.test(file) || file.includes("/video/upload/");
              return {
                id: `media-old-${idx}-${Date.now()}`,
                url: file,
                preview: file,
                type: isVid ? "video" : "image",
                file: null, // File cũ từ server không có đối tượng file mới
              };
            }
            const url = file.url || file.preview || null;
            const isVid = file.type === "video" || (url && VIDEO_REGEX.test(url));
            return {
              id: file.id || `media-old-${idx}-${Date.now()}`,
              url,
              preview: url,
              type: isVid ? "video" : "image",
              file: file.file || null,
              originalFile: file.originalFile || null,
              originalUrl: file.originalUrl || null,
              cropPercent: file.cropPercent,
            };
          })
          .filter((m) => m.url);
      } else if (post.images && Array.isArray(post.images) && post.images.length > 0) {
        initialMedia = post.images.map((url, idx) => {
          const isVid = VIDEO_REGEX.test(url) || url.includes("/video/upload/");
          return {
            id: `img-${idx}-${Date.now()}`,
            url,
            preview: url,
            type: isVid ? "video" : "image",
            file: null,
          };
        });
      }

      setMediaList(initialMedia);
      addingImageRef.current = false;
      cropHandledRef.current = false;
      tempOriginalFileRef.current = null;
    }
  }, [post, open]);

  // 1. Khi chọn ảnh mới từ máy
  const handleImageChange = (event) => {
    if (addingImageRef.current) return;
    const files = Array.from(event.target.files);
    if (files.length === 0) return;

    addingImageRef.current = true;
    const fileToCrop = files[0];

    // Reset value của input ngay lập tức để tránh trigger lại trên cùng một file
    event.target.value = "";

    const reader = new FileReader();
    reader.onload = () => {
      setImgSrcForCrop(reader.result);
      setEditingIndex(null);
      setInitialCrop(undefined);
      tempOriginalFileRef.current = fileToCrop;
      cropHandledRef.current = false; // mở khóa cho lần crop này
      setCropModalOpen(true);
    };
    reader.onerror = () => {
      addingImageRef.current = false;
    };
    reader.readAsDataURL(fileToCrop);
  };

  const urlToDataUrl = async (url) => {
    const res = await fetch(url, { mode: "cors", cache: "no-store" });
    const blob = await res.blob();
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => resolve(reader.result);
      reader.onerror = reject;
      reader.readAsDataURL(blob);
    });
  };

  const handleEditImage = async (index) => {
    const targetMedia = mediaList[index];
    if (!targetMedia) return;

    cropHandledRef.current = false;
    const fileToEdit = targetMedia.originalFile || targetMedia.file;

    let src;
    if (fileToEdit) {
      src = await new Promise((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(reader.result);
        reader.onerror = reject;
        reader.readAsDataURL(fileToEdit);
      });
    } else {
      const remoteUrl = targetMedia.originalUrl || targetMedia.preview || targetMedia.url;
      try {
        src = await urlToDataUrl(remoteUrl);
      } catch (err) {
        console.error("Cannot load remote image for crop:", err);
        src = remoteUrl; // fallback, vẫn có crossOrigin ở modal
      }
    }

    setImgSrcForCrop(src);
    setEditingIndex(index);
    setInitialCrop(targetMedia.cropPercent || undefined);
    setCropModalOpen(true);
  };

  const handleCropComplete = (croppedFile, percentCrop) => {
    // Chặn gọi lần 2 (double click / modal gọi lặp)
    if (cropHandledRef.current) return;
    cropHandledRef.current = true;

    const prevItem = editingIndex !== null ? mediaList[editingIndex] : null;

    const newImageItem = {
      id: `media-new-${Date.now()}-${Math.random()}`,
      file: croppedFile,
      // Giữ ảnh gốc: file gốc nếu là ảnh upload, hoặc URL gốc nếu là ảnh cũ từ server
      originalFile: prevItem ? prevItem.originalFile || null : tempOriginalFileRef.current,
      originalUrl: prevItem
        ? prevItem.originalUrl || (!prevItem.file ? prevItem.url : null)
        : null,
      cropPercent: percentCrop,
      preview: URL.createObjectURL(croppedFile),
      url: URL.createObjectURL(croppedFile),
      type: "image",
    };

    setMediaList((prev) => {
      if (editingIndex !== null && editingIndex >= 0 && editingIndex < prev.length) {
        const newList = [...prev];
        newList[editingIndex] = newImageItem;
        return newList;
      }
      return [...prev, newImageItem];
    });

    setEditingIndex(null);
    tempOriginalFileRef.current = null;
    addingImageRef.current = false;
    setCropModalOpen(false);
  };

  const handleCropClose = () => {
    setCropModalOpen(false);
    setEditingIndex(null);
    addingImageRef.current = false;
    tempOriginalFileRef.current = null;
  };

  const handleVideoChange = (event) => {
    const files = Array.from(event.target.files);
    if (files.length === 0) return;

    const newVideoItems = files.map((file) => ({
      id: `vid-new-${Date.now()}-${Math.random()}`,
      file,
      preview: URL.createObjectURL(file),
      url: URL.createObjectURL(file),
      type: "video",
    }));

    setMediaList((prev) => [...prev, ...newVideoItems]);
    event.target.value = "";
  };

  const handleRemoveMedia = (mediaIdToRemove) => {
    setMediaList((prev) => prev.filter((item) => item.id !== mediaIdToRemove));
  };

  const handleSave = () => {
    if (!content.trim() && mediaList.length === 0) return;

    const existingImageUrls = mediaList
      .filter((m) => !m.file && m.type === "image" && (m.url || m.preview))
      .map((m) => m.url || m.preview);

    const existingVideoUrls = mediaList
      .filter((m) => !m.file && m.type === "video" && (m.url || m.preview))
      .map((m) => m.url || m.preview);

    const allNewFiles = mediaList.filter((m) => m.file).map((m) => m.file);
    console.log("mediaList:", mediaList.length, "newFiles:", allNewFiles.length);
    onSave({
      postId: post.postId,
      content,
      privacy,
      files: allNewFiles,
      existingImageUrls,
      existingVideoUrls,
    });
  };

  const authorName = post?.name || post?.authorName || "User";
  const authorAvatar = post?.avatarUrl || post?.avatar || "";

  const canSave = Boolean(content.trim() || mediaList.length > 0) && !loading;

  return (
    <>
      <ImageCropModal
        isOpen={cropModalOpen}
        onClose={handleCropClose}
        imageSrc={imgSrcForCrop}
        aspectRate={undefined}
        defaultCrop={initialCrop}
        onCropComplete={handleCropComplete}
      />

      <Dialog
        open={open}
        onClose={loading ? undefined : onClose}
        maxWidth="sm"
        fullWidth
        aria-labelledby="edit-post-dialog-title"
        PaperProps={{
          sx: {
            borderRadius: 3,
            boxShadow: "0 10px 40px rgba(0,0,0,0.15)",
          },
        }}
      >
        <DialogTitle
          style={{ cursor: "move", textAlign: "center", fontWeight: "bold" }}
          id="edit-post-dialog-title"
        >
          Edit post
        </DialogTitle>

        <DialogContent dividers>
          <Stack direction="row" spacing={1.5} alignItems="center" mb={2}>
            <Avatar src={authorAvatar} alt={authorName} sx={{ width: 44, height: 44 }}>
              {authorName?.[0]}
            </Avatar>
            <Box>
              <Typography variant="subtitle1" fontWeight={700} lineHeight={1.2}>
                {authorName}
              </Typography>
              <Box sx={{ mt: 0.5 }}>
                <PostPrivacySelector
                  privacy={privacy}
                  isOwner={true}
                  onChange={(newPrivacy) => setPrivacy(newPrivacy)}
                  variant="selector"
                />
              </Box>
            </Box>
          </Stack>

          <TextField
            multiline
            fullWidth
            minRows={4}
            maxRows={10}
            placeholder="What's on your mind?"
            variant="outlined"
            value={content}
            onChange={(e) => setContent(e.target.value)}
          />

          {mediaList.length > 0 && (
            <Box sx={{ mt: 2, pt: 1, borderTop: "1px dashed", borderColor: "divider" }}>
              <Typography
                variant="caption"
                color="text.secondary"
                fontWeight={600}
                sx={{ mb: 1, display: "block" }}
              >
                Attached Media ({mediaList.length})
              </Typography>
              <Stack direction="row" spacing={1.5} sx={{ overflowX: "auto", pb: 1 }}>
                {mediaList.map((media, idx) => (
                  <Box
                    key={media.id || idx}
                    sx={{
                      position: "relative",
                      width: 100,
                      height: 100,
                      borderRadius: 2,
                      overflow: "hidden",
                      border: "1px solid",
                      borderColor: "divider",
                      flexShrink: 0,
                      bgcolor: media.type === "video" ? "black" : "transparent",
                    }}
                  >
                    {media.type === "video" ? (
                      <Box
                        component="video"
                        src={media.preview || media.url}
                        sx={{ width: "100%", height: "100%", objectFit: "cover" }}
                      />
                    ) : (
                      <Box
                        component="img"
                        src={media.preview || media.url}
                        alt={`Thumbnail ${idx + 1}`}
                        sx={{ width: "100%", height: "100%", objectFit: "cover" }}
                      />
                    )}

                    {media.type !== "video" && (
                      <Tooltip title="Edit image">
                        <IconButton
                          size="small"
                          onClick={() => handleEditImage(idx)}
                          sx={{
                            position: "absolute",
                            top: 4,
                            right: 32,
                            backgroundColor: "rgba(0, 0, 0, 0.6)",
                            color: "white",
                            p: 0.5,
                            "&:hover": { backgroundColor: "rgba(0, 0, 0, 0.85)" },
                          }}
                        >
                          <EditIcon sx={{ fontSize: 14 }} />
                        </IconButton>
                      </Tooltip>
                    )}

                    <Tooltip title="Remove">
                      <IconButton
                        size="small"
                        onClick={() => handleRemoveMedia(media.id)}
                        sx={{
                          position: "absolute",
                          top: 4,
                          right: 4,
                          backgroundColor: "rgba(0, 0, 0, 0.6)",
                          color: "white",
                          p: 0.5,
                          "&:hover": { backgroundColor: "rgba(0, 0, 0, 0.85)" },
                        }}
                      >
                        <DeleteOutlineIcon sx={{ fontSize: 16 }} />
                      </IconButton>
                    </Tooltip>
                  </Box>
                ))}
              </Stack>
            </Box>
          )}

          <Box mt={2} display="flex" gap={2} justifyContent="flex-start">
            <input
              accept="image/*"
              id="edit-upload-image"
              type="file"
              style={{ display: "none" }}
              onChange={handleImageChange}
            />
            <label htmlFor="edit-upload-image">
              <Button
                variant="outlined"
                component="span"
                sx={{ textTransform: "none", borderRadius: "20px", fontSize: "0.85rem" }}
              >
                + Add Image
              </Button>
            </label>

            <input
              accept="video/*"
              id="edit-upload-video"
              multiple
              type="file"
              style={{ display: "none" }}
              onChange={handleVideoChange}
            />
            <label htmlFor="edit-upload-video">
              <Button
                variant="outlined"
                component="span"
                sx={{ textTransform: "none", borderRadius: "20px", fontSize: "0.85rem" }}
              >
                + Add Video
              </Button>
            </label>
          </Box>
        </DialogContent>

        <DialogActions
          sx={{ px: 3, pb: 2.5, pt: 1.5, borderTop: "1px solid", borderColor: "divider" }}
        >
          <Button
            onClick={onClose}
            disabled={loading}
            variant="outlined"
            color="inherit"
            sx={{ borderRadius: 2, textTransform: "none", fontWeight: 600, px: 2.5 }}
          >
            Cancel
          </Button>
          <Button
            onClick={handleSave}
            disabled={!canSave}
            variant="contained"
            color="primary"
            startIcon={loading ? <CircularProgress size={16} color="inherit" /> : null}
            sx={{ borderRadius: 2, textTransform: "none", fontWeight: 700, px: 3, boxShadow: "none" }}
          >
            {loading ? "Saving..." : "Save changes"}
          </Button>
        </DialogActions>
      </Dialog>
    </>
  );
}