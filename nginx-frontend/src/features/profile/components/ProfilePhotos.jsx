import React, { useState } from "react";
import { Grid, Box, Card, Typography } from "@mui/material";
import PhotoCameraIcon from "@mui/icons-material/PhotoCamera";
import ProfileImagePreviewDialog from "./ProfileImagePreviewDialog";

export default function ProfilePhotos({ user, photos: customPhotos, userPosts }) {
  const [previewOpen, setPreviewOpen] = useState(false);
  const [previewIndex, setPreviewIndex] = useState(0);

  let photos = [];
  if (customPhotos && Array.isArray(customPhotos) && customPhotos.length > 0) {
    photos = customPhotos;
  } else if (userPosts && Array.isArray(userPosts) && userPosts.length > 0) {
    photos = userPosts.flatMap((post) => {
      const files = post.files || [];
      const images = post.images || [];
      const fromFiles = files
        .filter((f) => {
          const url = typeof f === "string" ? f : f.url || "";
          const type = typeof f === "string" ? "" : f.type || "";
          return type !== "video" && !/\.(mp4|webm|ogg|mov)(\?.*)?$/i.test(url);
        })
        .map((f) => (typeof f === "string" ? f : f.url));
      const fromImages = images.filter(
        (url) => !/\.(mp4|webm|ogg|mov)(\?.*)?$/i.test(url)
      );
      return [...new Set([...fromFiles, ...fromImages])].filter(Boolean);
    });
  } else if (user?.photos && Array.isArray(user.photos) && user.photos.length > 0) {
    photos = user.photos;
  } else if (user?.avatarUrl || user?.avatar) {
    photos = [user.avatarUrl || user.avatar];
  }

  const handlePhotoClick = (idx) => {
    setPreviewIndex(idx);
    setPreviewOpen(true);
  };

  if (photos.length === 0) {
    return (
      <Card sx={{ p: 4, textAlign: "center", borderRadius: 3, boxShadow: 1 }}>
        <Box sx={{ display: "flex", flexDirection: "column", alignItems: "center", gap: 1 }}>
          <PhotoCameraIcon sx={{ fontSize: 48, color: "text.secondary", opacity: 0.5 }} />
          <Typography variant="h6" color="text.secondary">
            No photos available
          </Typography>
          <Typography variant="body2" color="text.secondary">
            Uploaded photos will appear here.
          </Typography>
        </Box>
      </Card>
    );
  }

  return (
    <>
      <Grid container spacing={2}>
        {photos.map((p, idx) => (
          <Grid item xs={6} sm={4} md={3} key={idx}>
            <Box
              component="img"
              src={p}
              alt={`photo-${idx}`}
              onClick={() => handlePhotoClick(idx)}
              sx={{
                width: "100%",
                height: 180,
                objectFit: "cover",
                borderRadius: 2,
                boxShadow: 1,
                cursor: "pointer",
                transition: "0.2s",
                "&:hover": { transform: "scale(1.02)", opacity: 0.9 },
              }}
            />
          </Grid>
        ))}
      </Grid>

      <ProfileImagePreviewDialog
        open={previewOpen}
        onClose={() => setPreviewOpen(false)}
        images={photos}
        currentIndex={previewIndex}
      />
    </>
  );
}
