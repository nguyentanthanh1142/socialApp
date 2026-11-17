import { Box, Card, Button, Typography, Divider } from "@mui/material";
import LocationOnIcon from "@mui/icons-material/LocationOn";
import CakeIcon from "@mui/icons-material/Cake";
import EmailIcon from "@mui/icons-material/Email";
import WcIcon from "@mui/icons-material/Wc";
import EditIcon from "@mui/icons-material/Edit";
import dayjs from "dayjs";

/**
 * Sidebar card "Giới thiệu" — hiển thị city, birthday, email, gender.
 *
 * @param {object}   userDetails  - Dữ liệu người dùng đã load
 * @param {Function} onEditClick  - Callback chuyển sang tab Edit Profile
 */
export default function ProfileInfoCard({ userDetails, onEditClick }) {
  const infoRows = [
    {
      icon: <LocationOnIcon sx={{ color: "text.secondary", fontSize: 20 }} />,
      label: userDetails?.city || userDetails?.currentCity || null,
      placeholder: "Thêm thành phố",
    },
    {
      icon: <CakeIcon sx={{ color: "text.secondary", fontSize: 20 }} />,
      label: userDetails?.birthday
        ? dayjs(userDetails.birthday).format("DD/MM/YYYY")
        : null,
      placeholder: "Thêm ngày sinh",
    },
    {
      icon: <EmailIcon sx={{ color: "text.secondary", fontSize: 20 }} />,
      label: userDetails?.email || null,
      placeholder: "Thêm email",
    },
    {
      icon: <WcIcon sx={{ color: "text.secondary", fontSize: 20 }} />,
      label: userDetails?.gender
        ? userDetails.gender === "MALE"
          ? "Nam"
          : userDetails.gender === "FEMALE"
            ? "Nữ"
            : userDetails.gender
        : null,
      placeholder: "Thêm giới tính",
    },
  ];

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
          Giới thiệu
        </Typography>
      </Box>

      <Box sx={{ display: "flex", flexDirection: "column", gap: 1.5 }}>
        {infoRows
          .filter((row) => (onEditClick ? true : Boolean(row.label)))
          .map((row, idx) => (
            <Box key={idx} sx={{ display: "flex", alignItems: "center", gap: 1.25 }}>
              {row.icon}
              {row.label ? (
                <Typography
                  variant="body2"
                  sx={{ lineHeight: 1.4, color: "text.primary", fontWeight: 500 }}
                >
                  {row.label}
                </Typography>
              ) : (
                <Typography
                  variant="body2"
                  color="text.disabled"
                  sx={{
                    fontStyle: "italic",
                    cursor: onEditClick ? "pointer" : "default",
                    "&:hover": onEditClick ? { textDecoration: "underline" } : undefined,
                  }}
                  onClick={onEditClick}
                >
                  {row.placeholder}
                </Typography>
              )}
            </Box>
          ))}
        {!onEditClick && infoRows.filter((r) => Boolean(r.label)).length === 0 && (
          <Typography variant="body2" color="text.secondary" sx={{ fontStyle: "italic" }}>
            Chưa có thông tin giới thiệu.
          </Typography>
        )}
      </Box>

      {onEditClick && (
        <>
          <Divider sx={{ my: 1.75 }} />

          <Button
            fullWidth
            variant="outlined"
            size="small"
            startIcon={<EditIcon />}
            onClick={onEditClick}
            sx={{
              textTransform: "none",
              fontWeight: 600,
              borderRadius: 2,
              borderColor: "divider",
              color: "text.primary",
              "&:hover": { bgcolor: "action.hover", borderColor: "text.secondary" },
            }}
          >
            Chỉnh sửa thông tin
          </Button>
        </>
      )}
    </Card>
  );
}
