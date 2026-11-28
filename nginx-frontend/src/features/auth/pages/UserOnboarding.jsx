// src/features/auth/pages/UserOnboarding.jsx
import React, { useState, useContext, useRef, useEffect } from "react";
import { useNavigate } from "react-router-dom";
import {
  Box,
  Button,
  Step,
  StepLabel,
  Stepper,
  TextField,
  Typography,
  Alert,
  CircularProgress,
  Avatar,
  Paper,
  ToggleButton,
  ToggleButtonGroup,
  Fade,
  LinearProgress,
  Divider,
  Grid,
  Card,
  CardContent,
  Skeleton,
  Tooltip,
} from "@mui/material";
import { DatePicker } from "@mui/x-date-pickers/DatePicker";
import { LocalizationProvider } from "@mui/x-date-pickers/LocalizationProvider";
import { AdapterDayjs } from "@mui/x-date-pickers/AdapterDayjs";
import LightModeIcon from "@mui/icons-material/LightMode";
import DarkModeIcon from "@mui/icons-material/DarkMode";
import CheckCircleIcon from "@mui/icons-material/CheckCircle";
import PersonIcon from "@mui/icons-material/Person";
import PeopleIcon from "@mui/icons-material/People";
import PaletteIcon from "@mui/icons-material/Palette";
import CelebrationIcon from "@mui/icons-material/Celebration";
import PhotoCameraIcon from "@mui/icons-material/PhotoCamera";
import dayjs from "dayjs";

import { AuthContext } from "@/context/AuthContext";
import { useColorMode } from "@/context/ColorModeContext";
import { completeOnboarding, saveProfileOnboarding } from "../services/onboardingService";
import { getFriendsSuggestion, sendBatchFriendRequests } from "@/features/friends/services/friendService";
import { uploadAvatar } from "@/features/profile/services/userService";
import usePageTitle from "@/hooks/usePageTitle";
import { getAvatarUrl } from "@/utils/avatarUtils";
import StepProfileSetup from "../components/onboarding/StepProfileSetup";
import StepSuggestedFriends from "../components/onboarding/StepSuggestedFriends";
import StepThemePreference from "../components/onboarding/StepThemePreference";
import StepWelcome from "../components/onboarding/StepWelcome";

// ────────────────────────────────────────────────────────────────────────────
const STEPS = [
  { label: "Profile Setup", icon: <PersonIcon /> },
  { label: "Suggested Friends", icon: <PeopleIcon /> },
  { label: "Theme Preference", icon: <PaletteIcon /> },
  { label: "Welcome!", icon: <CelebrationIcon /> },
];

export default function UserOnboarding() {
  usePageTitle("Complete Profile");

  const navigate = useNavigate();
  const { completeOnboardingFlag } = useContext(AuthContext);
  const { mode, setMode } = useColorMode();

  const [activeStep, setActiveStep] = useState(0);
  const [loading, setLoading] = useState(false);
  const [apiError, setApiError] = useState(null);

  // Form values
  const [values, setValues] = useState({
    firstName: "",
    lastName: "",
    phoneNumber: "",
    avatarUrl: "",
    bio: "",
    currentCity: "",
    hometown: "",
    country: "",
    birthday: null,
    gender: null,
  });
  const [uploadingAvatar, setUploadingAvatar] = useState(false);
  const [errors, setErrors] = useState({});
  const [preferredTheme, setPreferredTheme] = useState(mode); // synced with live theme

  const abortRef = useRef(null);
  useEffect(() => () => abortRef.current?.abort(), []);

  const friendsStepNextHandlerRef = useRef(null);

  const handleChange = (field, value) => {
    setValues((prev) => ({ ...prev, [field]: value }));
    if (errors[field]) setErrors((prev) => ({ ...prev, [field]: "" }));
  };

  const handleThemeSelect = (newTheme) => {
    setPreferredTheme(newTheme);
    setMode(newTheme);
  };

  const validateStep1 = () => {
    const next = {};
    if (!values.firstName.trim())
      next.firstName = "First name is required.";
    else if (values.firstName.trim().length < 2)
      next.firstName = "First name must be at least 2 characters.";
    if (!values.lastName.trim())
      next.lastName = "Last name is required.";
    else if (values.lastName.trim().length < 2)
      next.lastName = "Last name must be at least 2 characters.";
    if (values.phoneNumber && !/^[\d\s\+\-\(\)]{7,20}$/.test(values.phoneNumber))
      next.phoneNumber = "Please enter a valid phone number.";
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const handleNext = async () => {
    if (activeStep === 0 && !validateStep1()) return;

    // Step 1 -> Step 2: Save profile data incrementally
    if (activeStep === 0) {
      setLoading(true);
      setApiError(null);
      abortRef.current = new AbortController();
      try {
        await saveProfileOnboarding(
          {
            firstName: values.firstName.trim(),
            lastName: values.lastName.trim(),
            phoneNumber: values.phoneNumber.trim(),
            avatarUrl: values.avatarUrl.trim(),
            bio: values.bio.trim(),
            currentCity: values.currentCity.trim(),
            hometown: values.hometown.trim(),
            country: values.country.trim(),
            birthday: values.birthday ? values.birthday.format("YYYY-MM-DD") : null,
            gender: values.gender,
          },
          abortRef.current.signal
        );
      } catch (err) {
        if (err.name === "CanceledError" || err.name === "AbortError") return;
        const msg =
          err?.response?.data?.message ||
          "Failed to save profile. Please try again.";
        setApiError(msg);
        setLoading(false);
        return;
      } finally {
        setLoading(false);
      }
    }

    setActiveStep((s) => s + 1);
  };

  const handleBack = () => setActiveStep((s) => s - 1);

  const handleSubmit = async () => {
    setLoading(true);
    setApiError(null);

    abortRef.current = new AbortController();

    try {
      await completeOnboarding(
        {
          firstName: values.firstName.trim(),
          lastName: values.lastName.trim(),
          phoneNumber: values.phoneNumber.trim(),
          avatarUrl: values.avatarUrl.trim(),
          bio: values.bio.trim(),
          currentCity: values.currentCity.trim(),
          hometown: values.hometown.trim(),
          country: values.country.trim(),
          birthday: values.birthday ? values.birthday.format("YYYY-MM-DD") : null,
          preferredTheme,
        },
        abortRef.current.signal
      );

      completeOnboardingFlag();

      setActiveStep(3);
    } catch (err) {
      if (err.name === "CanceledError" || err.name === "AbortError") return;
      const msg =
        err?.response?.data?.message ||
        "Something went wrong. Please try again.";
      setApiError(msg);
    } finally {
      setLoading(false);
    }
  };

  const handleGoToFeed = () => navigate("/", { replace: true });

  const handleAvatarUpload = async (formData) => {
    setUploadingAvatar(true);
    try {
      const response = await uploadAvatar(formData);
      const imageUrl = response.data?.result?.avatar || response.data?.result;
      setValues((prev) => ({ ...prev, avatarUrl: imageUrl }));
    } finally {
      setUploadingAvatar(false);
    }
  };

  // ── Render ────────────────────────────────────────────────────────────────
  return (
    <Box
      sx={{
        minHeight: "100vh",
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        bgcolor: "background.default",
        px: 2,
        py: 4,
      }}
    >
      <Paper
        elevation={4}
        sx={{
          width: "100%",
          maxWidth: 520,
          borderRadius: 4,
          overflow: "hidden",
        }}
      >
        {/* Progress bar at the top */}
        <LinearProgress
          variant="determinate"
          value={((activeStep + 1) / STEPS.length) * 100}
          sx={{ height: 4 }}
        />

        <Box sx={{ p: { xs: 3, sm: 5 } }}>
          {/* Header */}
          <Typography variant="h5" fontWeight={700} mb={0.5}>
            Welcome to Social App 👋
          </Typography>
          <Typography variant="body2" color="text.secondary" mb={3}>
            Let's set up your profile in just a few steps.
          </Typography>

          {/* MUI Stepper */}
          <Stepper activeStep={activeStep} alternativeLabel sx={{ mb: 4 }}>
            {STEPS.map((step) => (
              <Step key={step.label}>
                <StepLabel>{step.label}</StepLabel>
              </Step>
            ))}
          </Stepper>

          <Divider sx={{ mb: 3 }} />

          {/* Step content */}
          {activeStep === 0 && (
            <StepProfileSetup
              values={values}
              onChange={handleChange}
              errors={errors}
              onAvatarUpload={handleAvatarUpload}
              uploadingAvatar={uploadingAvatar}
            />
          )}
          {activeStep === 1 && (
            <StepSuggestedFriends
              onSkip={() => setActiveStep(2)}
              onNext={() => setActiveStep(2)}
              onGetNextHandler={(handler) => {
                friendsStepNextHandlerRef.current = handler;
              }}
            />
          )}
          {activeStep === 2 && (
            <StepThemePreference
              selectedTheme={preferredTheme}
              onSelect={handleThemeSelect}
            />
          )}
          {activeStep === 3 && <StepWelcome firstName={values.firstName} />}

          {/* API error banner */}
          {apiError && (
            <Alert severity="error" sx={{ mt: 2 }} onClose={() => setApiError(null)}>
              {apiError}
            </Alert>
          )}

          {/* Navigation buttons */}
          <Box
            sx={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              marginTop: '24px',
            }}
          >
            {/* Left Group: Back and Skip buttons */}
            <Box sx={{ display: 'flex', gap: '12px' }}>
              {activeStep > 0 && activeStep < 3 && (
                <Button variant="outlined" onClick={handleBack} disabled={loading}>
                  Back
                </Button>
              )}
              {activeStep === 1 && (
                <Button variant="text" onClick={() => setActiveStep(2)}>
                  Skip
                </Button>
              )}
            </Box>

            {/* Right Group: Next / Submit / Go to Feed */}
            {activeStep === 0 && (
              <Button
                id="onboarding-next-step1"
                variant="contained"
                onClick={handleNext}
                disabled={loading}
                size="large"
                sx={{ minWidth: 120 }}
              >
                {loading ? <CircularProgress size={22} color="inherit" /> : 'Next'}
              </Button>
            )}

            {activeStep === 1 && (
              <Button
                variant="contained"
                onClick={() => friendsStepNextHandlerRef.current?.()}
                disabled={loading}
                size="large"
                sx={{ minWidth: 120 }}
              >
                Next
              </Button>
            )}

            {activeStep === 2 && (
              <Button
                id="onboarding-submit"
                variant="contained"
                onClick={handleSubmit}
                disabled={loading}
                size="large"
                sx={{ minWidth: 140 }}
              >
                {loading ? (
                  <CircularProgress size={22} color="inherit" />
                ) : (
                  'Complete Setup'
                )}
              </Button>
            )}

            {activeStep === 3 && (
              <Button
                id="onboarding-go-feed"
                variant="contained"
                color="success"
                onClick={handleGoToFeed}
                size="large"
                fullWidth
              >
                Go to Feed 🚀
              </Button>
            )}
          </Box>
        </Box>
      </Paper>
    </Box>
  );
}
