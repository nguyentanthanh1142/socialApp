import React, { useState } from "react";
import {
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Paper,
  Button,
  Avatar,
  TextField,
  Stack,
  Box,
  IconButton,
  Typography,
  Divider,
  Tooltip,
} from "@mui/material";
import Draggable from "react-draggable";
import DeleteOutlineIcon from "@mui/icons-material/DeleteOutline";
import EditIcon from "@mui/icons-material/Edit";
import VideocamIcon from "@mui/icons-material/Videocam";
import PhotoLibraryIcon from "@mui/icons-material/PhotoLibrary";
import FlagIcon from "@mui/icons-material/Flag";

import { useUser } from "@/providers/UserProvider";
import PostPrivacySelector from "./PostPrivacySelector";
import { ImageCropModal } from "@/components/index";

const PaperComponent = React.forwardRef(function PaperComponent(props, ref) {
  const nodeRef = React.useRef(null);
  return (
    <Draggable
      nodeRef={nodeRef}
      handle="#draggable-dialog-title"
      cancel={'[class*="MuiDialogContent-root"]'}
    >
      <Paper ref={nodeRef} {...props} />
    </Draggable>
  );
});

export default function DialogCreatePost({
  open,
  onOpen,
  onClose,
  newPostContent,
  setNewPostContent,
  setSelectedImages,
  selectedImages,
  onPost,
  currentUser: propCurrentUser,
}) {
  const [selectedVideos, setSelectedVideos] = useState([]);
  const [privacy, setPrivacy] = useState("PUBLIC");

  // States hỗ trợ Crop ảnh cho Post
  const [cropModalOpen, setCropModalOpen] = useState(false);
  const [imgSrcForCrop, setImgSrcForCrop] = useState("");
  const [editingIndex, setEditingIndex] = useState(null);
  const [initialCrop, setInitialCrop] = useState(undefined);

  const { currentUser: contextUser } = useUser();
  const currentUser = propCurrentUser || contextUser;

  const displayName =
    currentUser?.name ||
    currentUser?.displayName ||
    [currentUser?.firstname, currentUser?.lastname].filter(Boolean).join(" ") ||
    currentUser?.username ||
    "User";
  const avatarSrc = currentUser?.avatarUrl || currentUser?.avatar || "";

  // 1. Khi chọn ảnh mới từ máy
  const handleImageChange = (event) => {
    const files = Array.from(event.target.files);
    if (files.length === 0) return;

    const fileToCrop = files[0];
    const reader = new FileReader();
    reader.onload = () => {
      setImgSrcForCrop(reader.result);
      setEditingIndex(null); // Thêm mới
      setInitialCrop(undefined); // Mới thì dùng khung mặc định
      window._tempOriginalFile = fileToCrop;
      setCropModalOpen(true);
    };
    reader.readAsDataURL(fileToCrop);

    event.target.value = "";
  };

  // 2. Khi bấm nút Edit trên ảnh đã chọn
  const handleEditImage = (index) => {
    const targetImage = selectedImages[index];
    const fileToEdit = targetImage.originalFile || targetImage.file;

    const reader = new FileReader();
    reader.onload = () => {
      setImgSrcForCrop(reader.result);
      setEditingIndex(index); // Đang sửa tại vị trí index
      setInitialCrop(targetImage.cropPercent || undefined); // Truyền lại tọa độ cũ
      setCropModalOpen(true);
    };
    reader.readAsDataURL(fileToEdit);
  };

  // 3. Sau khi crop xong từ Modal
  const handleCropComplete = (croppedFile, percentCrop) => {
    const origFile =
      editingIndex !== null
        ? selectedImages[editingIndex].originalFile
        : window._tempOriginalFile;

    const newImageItem = {
      file: croppedFile, // File ảnh đã crop để gửi API
      originalFile: origFile, // File gốc để dành cho lần sửa sau
      cropPercent: percentCrop, // Lưu lại tọa độ % khung crop
      preview: URL.createObjectURL(croppedFile),
    };

    if (editingIndex !== null) {
      setSelectedImages((prev) => {
        const newList = [...prev];
        newList[editingIndex] = newImageItem;
        return newList;
      });
    } else {
      setSelectedImages((prev) => [...prev, newImageItem]);
    }
  };

  const handleVideoChange = (event) => {
    const files = Array.from(event.target.files);
    const videoPreviews = files.map((file) => ({
      file,
      preview: URL.createObjectURL(file),
    }));
    setSelectedVideos((prev) => [...prev, ...videoPreviews]);
    event.target.value = "";
  };

  const handleRemoveImage = (index) => {
    setSelectedImages((prev) => {
      const newList = [...prev];
      newList.splice(index, 1);
      return newList;
    });
  };

  const handleRemoveVideo = (index) => {
    setSelectedVideos((prev) => {
      const newList = [...prev];
      newList.splice(index, 1);
      return newList;
    });
  };

  const handlePost = () => {
    const files = [
      ...selectedImages.map((i) => i.file),
      ...selectedVideos.map((v) => v.file),
    ];
    onPost(newPostContent, files, privacy);
    setNewPostContent("");
    setSelectedImages([]);
    setSelectedVideos([]);
    setPrivacy("PUBLIC");
  };

  return (
    <>
      {/* Modal Crop Ảnh */}
      <ImageCropModal
        isOpen={cropModalOpen}
        onClose={() => setCropModalOpen(false)}
        imageSrc={imgSrcForCrop}
        aspectRate={undefined}
        defaultCrop={initialCrop}
        onCropComplete={handleCropComplete}
      />

      <Box sx={{ width: "100%" }}>
        <Box display="flex" alignItems="center" gap={1.5} width="100%">
          <Avatar alt={displayName} src={avatarSrc} sx={{ width: 40, height: 40 }} />
          <Button
            onClick={onOpen}
            fullWidth
            sx={{
              borderRadius: "20px",
              justifyContent: "flex-start",
              px: 2,
              py: 1,
              bgcolor: "#f0f2f5",
              color: "#65676b",
              textTransform: "none",
              fontSize: "0.95rem",
              fontWeight: 500,
              "&:hover": { bgcolor: "#e4e6eb" },
            }}
          >
            What's on your mind?
          </Button>
        </Box>

        <Divider sx={{ my: 1.5 }} />

        <Box display="flex" alignItems="center" justifyContent="space-between">
          <Button
            startIcon={<VideocamIcon sx={{ color: "#f3425f" }} />}
            onClick={onOpen}
            sx={{
              textTransform: "none",
              color: "#65676b",
              fontWeight: 600,
              fontSize: "0.85rem",
              flex: 1,
              py: 0.75,
              borderRadius: 2,
              "&:hover": { bgcolor: "#f0f2f5" },
            }}
          >
            Live video
          </Button>
          <Button
            startIcon={<PhotoLibraryIcon sx={{ color: "#45bd62" }} />}
            onClick={onOpen}
            sx={{
              textTransform: "none",
              color: "#65676b",
              fontWeight: 600,
              fontSize: "0.85rem",
              flex: 1,
              py: 0.75,
              borderRadius: 2,
              "&:hover": { bgcolor: "#f0f2f5" },
            }}
          >
            Photo/video
          </Button>
          <Button
            startIcon={<FlagIcon sx={{ color: "#1877f2" }} />}
            onClick={onOpen}
            sx={{
              textTransform: "none",
              color: "#65676b",
              fontWeight: 600,
              fontSize: "0.85rem",
              flex: 1,
              py: 0.75,
              borderRadius: 2,
              "&:hover": { bgcolor: "#f0f2f5" },
            }}
          >
            Life update
          </Button>
        </Box>
      </Box>

      <Dialog
        open={open}
        onClose={onClose}
        PaperComponent={PaperComponent}
        aria-labelledby="draggable-dialog-title"
        fullWidth
        maxWidth="sm"
      >
        <DialogTitle
          style={{ cursor: "move", textAlign: "center", fontWeight: "bold" }}
          id="draggable-dialog-title"
        >
          Create post
        </DialogTitle>

        <DialogContent dividers>
          <Stack direction="row" spacing={1.5} alignItems="center" mb={2}>
            <Avatar alt={displayName} src={avatarSrc} sx={{ width: 44, height: 44 }}>
              {displayName?.[0]}
            </Avatar>
            <Box>
              <Typography variant="subtitle1" fontWeight={700} lineHeight={1.2}>
                {displayName}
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
            value={newPostContent}
            onChange={(e) => setNewPostContent(e.target.value)}
          />

          {/* Attached Media Thumbnails (Images & Videos) - Đồng bộ style với EditPostDialog */}
          {(selectedImages.length > 0 || selectedVideos.length > 0) && (
            <Box sx={{ mt: 2, pt: 1, borderTop: "1px dashed", borderColor: "divider" }}>
              <Typography variant="caption" color="text.secondary" fontWeight={600} sx={{ mb: 1, display: "block" }}>
                Attached Media ({selectedImages.length + selectedVideos.length})
              </Typography>
              <Stack direction="row" spacing={1.5} sx={{ overflowX: "auto", pb: 1 }}>
                {/* Images */}
                {selectedImages.map((img, index) => (
                  <Box
                    key={index}
                    sx={{
                      position: "relative",
                      width: 100,
                      height: 100,
                      borderRadius: 2,
                      overflow: "hidden",
                      border: "1px solid",
                      borderColor: "divider",
                      flexShrink: 0,
                    }}
                  >
                    <Box
                      component="img"
                      src={img.preview}
                      alt={`preview-${index}`}
                      sx={{ width: "100%", height: "100%", objectFit: "cover" }}
                    />

                    {/* Nút Edit */}
                    <Tooltip title="Edit image">
                      <IconButton
                        size="small"
                        onClick={() => handleEditImage(index)}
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

                    {/* Nút Xóa */}
                    <Tooltip title="Remove media">
                      <IconButton
                        size="small"
                        onClick={() => handleRemoveImage(index)}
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

                {/* Videos */}
                {selectedVideos.map((vid, index) => (
                  <Box
                    key={index}
                    sx={{
                      position: "relative",
                      width: 100,
                      height: 100,
                      borderRadius: 2,
                      overflow: "hidden",
                      border: "1px solid",
                      borderColor: "divider",
                      flexShrink: 0,
                      bgcolor: "black",
                    }}
                  >
                    <Box
                      component="video"
                      src={vid.preview}
                      sx={{ width: "100%", height: "100%", objectFit: "cover" }}
                    />
                    <Tooltip title="Remove video">
                      <IconButton
                        size="small"
                        onClick={() => handleRemoveVideo(index)}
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
              id="upload-image"
              multiple
              type="file"
              style={{ display: "none" }}
              onChange={handleImageChange}
            />
            <label htmlFor="upload-image">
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
              id="upload-video"
              multiple
              type="file"
              style={{ display: "none" }}
              onChange={handleVideoChange}
            />
            <label htmlFor="upload-video">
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

        <DialogActions sx={{ px: 3, pb: 2.5, pt: 1.5, borderTop: "1px solid", borderColor: "divider" }}>
          <Button onClick={onClose} variant="outlined" color="inherit" sx={{ borderRadius: 2, textTransform: "none", fontWeight: 600, px: 2.5 }}>
            Close
          </Button>
          <Button
            onClick={handlePost}
            disabled={!newPostContent?.trim() && selectedImages.length === 0 && selectedVideos.length === 0}
            variant="contained"
            color="primary"
            sx={{ borderRadius: 2, textTransform: "none", fontWeight: 700, px: 3, boxShadow: "none" }}
          >
            Post
          </Button>
        </DialogActions>
      </Dialog>
    </>
  );
}