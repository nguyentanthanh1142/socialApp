import { Box, Card, Typography } from "@mui/material";
import CollectionsIcon from "@mui/icons-material/Collections";

/**
 * Tab "Photos" — hiển thị toàn bộ ảnh trích từ bài viết dưới dạng grid.
 *
 * @param {object[]} userPosts  - Danh sách bài viết đã chuẩn hóa
 * @param {Function} onImageClick - (imageUrls: string[], index: number) => void
 */
export default function ProfilePhotosTab({ userPosts, onImageClick }) {
  const allPhotos = userPosts.flatMap((post) => {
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

    const merged = [...new Set([...fromFiles, ...fromImages])].filter(Boolean);
    return merged.map((url) => ({ url, postId: post.postId }));
  });

  if (allPhotos.length === 0) {
    return (
      <Card
        sx={{
          p: 6,
          textAlign: "center",
          borderRadius: 3,
          border: "1px dashed",
          borderColor: "divider",
          boxShadow: 0,
        }}
      >
        <CollectionsIcon sx={{ fontSize: 56, color: "text.disabled", mb: 1.5 }} />
        <Typography variant="h6" color="text.secondary" fontWeight={600}>
          No photos yet
        </Typography>
        <Typography variant="body2" color="text.disabled" mt={0.5}>
          Photos from your posts will appear here.
        </Typography>
      </Card>
    );
  }

  return (
    <Box>
      <Typography
        variant="subtitle1"
        fontWeight={700}
        sx={{ mb: 2, color: "text.secondary", letterSpacing: 0.3 }}
      >
        {allPhotos.length} photo{allPhotos.length !== 1 ? "s" : ""}
      </Typography>

      <Box
        sx={{
          display: "grid",
          gridTemplateColumns: {
            xs: "repeat(2, 1fr)",
            sm: "repeat(3, 1fr)",
            md: "repeat(4, 1fr)",
          },
          gap: 1.25,
        }}
      >
        {allPhotos.map((photo, idx) => (
          <Box
            key={`${photo.postId}-${idx}`}
            onClick={() => onImageClick(allPhotos.map((p) => p.url), idx)}
            sx={{
              aspectRatio: "1 / 1",
              borderRadius: 2.5,
              overflow: "hidden",
              cursor: "pointer",
              position: "relative",
              bgcolor: "grey.100",
              "&:hover .photo-overlay": { opacity: 1 },
              "&:hover img": { transform: "scale(1.07)" },
            }}
          >
            <Box
              component="img"
              src={photo.url}
              alt={`Photo ${idx + 1}`}
              sx={{
                width: "100%",
                height: "100%",
                objectFit: "cover",
                display: "block",
                transition: "transform 0.35s ease",
              }}
            />
            <Box
              className="photo-overlay"
              sx={{
                position: "absolute",
                inset: 0,
                bgcolor: "rgba(0,0,0,0.28)",
                opacity: 0,
                transition: "opacity 0.25s ease",
                display: "flex",
                alignItems: "center",
                justifyContent: "center",
              }}
            >
              <CollectionsIcon sx={{ color: "white", fontSize: 30, opacity: 0.9 }} />
            </Box>
          </Box>
        ))}
      </Box>
    </Box>
  );
}
