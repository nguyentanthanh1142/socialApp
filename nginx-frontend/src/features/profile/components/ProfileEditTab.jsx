import { Box, Card, TextField, Button, CircularProgress, Typography } from "@mui/material";
import { DatePicker } from "@mui/x-date-pickers/DatePicker";
import { LocalizationProvider } from "@mui/x-date-pickers/LocalizationProvider";
import { AdapterDayjs } from "@mui/x-date-pickers/AdapterDayjs";
import PersonIcon from "@mui/icons-material/Person";
import EmailIcon from "@mui/icons-material/Email";
import LocationCityIcon from "@mui/icons-material/LocationCity";
import CakeIcon from "@mui/icons-material/Cake";
import SaveIcon from "@mui/icons-material/Save";

/**
 * Tab "Edit Profile" — form chỉnh sửa thông tin cơ bản + lưu.
 */
export default function ProfileEditTab({
  firstname,
  setFirstName,
  lastname,
  setLastName,
  email,
  setEmail,
  city,
  setCity,
  birthday,
  setDob,
  updateLoading,
  onSave,
}) {
  return (
    <Box sx={{ display: "flex", flexDirection: "column", gap: 2.5 }}>
      {/* ── Card 1: Basic Information ── */}
      <Card
        sx={{
          borderRadius: 3,
          boxShadow: "0 2px 12px rgba(0,0,0,0.07)",
          border: "1px solid",
          borderColor: "divider",
          overflow: "visible",
        }}
      >
        <Box
          sx={{
            px: 3,
            pt: 2.5,
            pb: 1,
            display: "flex",
            alignItems: "center",
            gap: 1,
            borderBottom: "1px solid",
            borderColor: "divider",
          }}
        >
          <PersonIcon sx={{ color: "primary.main", fontSize: 22 }} />
          <Typography fontWeight={700} fontSize="0.95rem" color="primary.main">
            Basic Information
          </Typography>
        </Box>

        <Box
          sx={{
            px: 3,
            pt: 3,
            pb: 3,
            display: "grid",
            gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr" },
            gap: 2.5,
          }}
        >
          <TextField
            label="First Name"
            variant="outlined"
            fullWidth
            size="small"
            value={firstname}
            onChange={(e) => setFirstName(e.target.value)}
            InputProps={{
              startAdornment: (
                <PersonIcon sx={{ color: "text.disabled", fontSize: 18, mr: 0.75 }} />
              ),
            }}
            sx={{ "& .MuiOutlinedInput-root": { borderRadius: 2 } }}
          />
          <TextField
            label="Last Name"
            variant="outlined"
            fullWidth
            size="small"
            value={lastname}
            onChange={(e) => setLastName(e.target.value)}
            InputProps={{
              startAdornment: (
                <PersonIcon sx={{ color: "text.disabled", fontSize: 18, mr: 0.75 }} />
              ),
            }}
            sx={{ "& .MuiOutlinedInput-root": { borderRadius: 2 } }}
          />
        </Box>
      </Card>

      {/* ── Card 2: Contact & Details ── */}
      <Card
        sx={{
          borderRadius: 3,
          boxShadow: "0 2px 12px rgba(0,0,0,0.07)",
          border: "1px solid",
          borderColor: "divider",
          overflow: "visible",
        }}
      >
        <Box
          sx={{
            px: 3,
            pt: 2.5,
            pb: 1,
            display: "flex",
            alignItems: "center",
            gap: 1,
            borderBottom: "1px solid",
            borderColor: "divider",
          }}
        >
          <EmailIcon sx={{ color: "primary.main", fontSize: 22 }} />
          <Typography fontWeight={700} fontSize="0.95rem" color="primary.main">
            Contact &amp; Details
          </Typography>
        </Box>

        <Box
          sx={{
            px: 3,
            pt: 3,
            pb: 3,
            display: "flex",
            flexDirection: "column",
            gap: 2.5,
          }}
        >
          <TextField
            label="Email"
            variant="outlined"
            fullWidth
            size="small"
            type="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            InputProps={{
              startAdornment: (
                <EmailIcon sx={{ color: "text.disabled", fontSize: 18, mr: 0.75 }} />
              ),
            }}
            sx={{ "& .MuiOutlinedInput-root": { borderRadius: 2 } }}
          />

          <TextField
            label="Current City"
            variant="outlined"
            fullWidth
            size="small"
            value={city}
            onChange={(e) => setCity(e.target.value)}
            InputProps={{
              startAdornment: (
                <LocationCityIcon sx={{ color: "text.disabled", fontSize: 18, mr: 0.75 }} />
              ),
            }}
            sx={{ "& .MuiOutlinedInput-root": { borderRadius: 2 } }}
          />

          <LocalizationProvider dateAdapter={AdapterDayjs}>
            <DatePicker
              label="Birthday"
              value={birthday}
              onChange={(newValue) => setDob(newValue)}
              slotProps={{
                textField: {
                  size: "small",
                  fullWidth: true,
                  InputProps: {
                    startAdornment: (
                      <CakeIcon sx={{ color: "text.disabled", fontSize: 18, mr: 0.75 }} />
                    ),
                  },
                  sx: { "& .MuiOutlinedInput-root": { borderRadius: 2 } },
                },
              }}
            />
          </LocalizationProvider>
        </Box>
      </Card>

      {/* ── Save Button Row ── */}
      <Box sx={{ display: "flex", justifyContent: "flex-end", pt: 0.5 }}>
        <Button
          variant="contained"
          size="large"
          onClick={onSave}
          disabled={updateLoading}
          startIcon={
            updateLoading ? (
              <CircularProgress size={18} sx={{ color: "inherit" }} />
            ) : (
              <SaveIcon />
            )
          }
          sx={{
            px: 4,
            py: 1.25,
            fontWeight: 700,
            fontSize: "0.92rem",
            borderRadius: 2.5,
            textTransform: "none",
            background: "linear-gradient(135deg, #1877f2 0%, #42a5f5 100%)",
            boxShadow: "0 4px 14px rgba(24,119,242,0.35)",
            transition: "all 0.2s ease",
            "&:hover": {
              background: "linear-gradient(135deg, #166fe5 0%, #1e88e5 100%)",
              boxShadow: "0 6px 20px rgba(24,119,242,0.45)",
              transform: "translateY(-1px)",
            },
            "&:active": { transform: "translateY(0px)" },
            "&.Mui-disabled": { opacity: 0.7 },
          }}
        >
          {updateLoading ? "Saving..." : "Save Changes"}
        </Button>
      </Box>
    </Box>
  );
}
