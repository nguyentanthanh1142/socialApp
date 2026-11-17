import { Box, Card, Button, Typography } from "@mui/material";
import CollectionsIcon from "@mui/icons-material/Collections";
import ChevronRightIcon from "@mui/icons-material/ChevronRight";

/**
 * Sidebar card ảnh xem trước (tối đa 9 ảnh dạng 3×3 grid).
 * Tự trích ảnh từ `userPosts` — chỉ lấy file không phải video.
 *
 * @param {object[]} userPosts   - Danh sách bài viết đã chuẩn hóa
 * @param {Function} onViewAll   - Callback chuyển sang tab Photos
 * @param {Function} onImageClick - (imageUrls: string[], index: number) => void
 */
export default function ProfileSidebarPhotos({ userPosts, onViewAll, onImageClick }) {
  const sidebarPhotos = (userPosts || [])
    .flatMap((post) => {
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
    })
    .slice(0, 9);

  return (
    <Card
      sx={{
        borderRadius: 2.5,
        boxShadow: "0 1px 3px rgba(0,0,0,0.08)",
        border: "1px solid",
        borderColor: "divider",
        p: 2,
      }}
    >
      <Box
        sx={{
          display: "flex",
          alignItems: "center",
          justifyContent: "space-between",
          mb: 1.5,
        }}
      >
        <Typography fontWeight={700} fontSize="1.15rem">
          Ảnh
        </Typography>
        <Button
          size="small"
          endIcon={<ChevronRightIcon />}
          onClick={onViewAll}
          sx={{
            textTransform: "none",
            fontWeight: 600,
            color: "primary.main",
            fontSize: "0.85rem",
          }}
        >
          Xem tất cả
        </Button>
      </Box>

      {sidebarPhotos.length === 0 ? (
        <Box
          sx={{
            py: 3,
            textAlign: "center",
            border: "1px dashed",
            borderColor: "divider",
            borderRadius: 2,
          }}
        >
          <CollectionsIcon sx={{ fontSize: 36, color: "text.disabled", mb: 0.5 }} />
          <Typography variant="caption" color="text.disabled" display="block">
            Chưa có ảnh nào
          </Typography>
        </Box>
      ) : (
        <Box
          sx={{
            display: "grid",
            gridTemplateColumns: "repeat(3, 1fr)",
            gap: 0.75,
          }}
        >
          {sidebarPhotos.map((url, idx) => (
            <Box
              key={idx}
              onClick={() => onImageClick(sidebarPhotos, idx)}
              sx={{
                aspectRatio: "1 / 1",
                borderRadius: 1.5,
                overflow: "hidden",
                cursor: "pointer",
                position: "relative",
                "&:hover img": { transform: "scale(1.08)", opacity: 0.85 },
              }}
            >
              <Box
                component="img"
                src={url}
                alt={`photo-${idx}`}
                sx={{
                  width: "100%",
                  height: "100%",
                  objectFit: "cover",
                  display: "block",
                  transition: "transform 0.3s ease, opacity 0.3s ease",
                }}
              />
            </Box>
          ))}
        </Box>
      )}
    </Card>
  );
}
