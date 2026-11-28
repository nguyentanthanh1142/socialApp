import { useState, useRef } from "react";
import { uploadAvatar, uploadCover } from "../services/userService";

/**
 * Custom hook to manage avatar & cover image uploads (picker, cropping modal, and API calls).
 *
 * @param {object}   options
 * @param {Function} options.onUserUpdated - Callback when avatar or cover is updated ({ avatar, coverUrl, ... })
 * @param {Function} options.showToast     - Callback to show toast message (msg, severity)
 */
export default function useProfileMediaUpload({ onUserUpdated, showToast }) {
  const fileInputRef = useRef(null);
  const coverFileInputRef = useRef(null);

  const [uploading, setUploading] = useState(false);
  const [uploadingCover, setUploadingCover] = useState(false);

  const [cropModalOpen, setCropModalOpen] = useState(false);
  const [imgSrcForCrop, setImgSrcForCrop] = useState("");
  const [cropAspectRate, setCropAspectRate] = useState(1);
  const [pendingUploadType, setPendingUploadType] = useState(null);

  const handleAvatarClick = () => {
    fileInputRef.current?.click();
  };

  const handleCoverClick = () => {
    coverFileInputRef.current?.click();
  };

  const handleFileSelect = (event) => {
    const file = event.target.files?.[0];
    if (!file) return;

    if (!file.type.match("image.*")) {
      showToast?.("Please select a valid image file.", "error");
      return;
    }

    setPendingUploadType("AVATAR");
    setCropAspectRate(1); // 1:1 for avatar
    const reader = new FileReader();
    reader.onload = () => {
      setImgSrcForCrop(reader.result);
      setCropModalOpen(true);
    };
    reader.readAsDataURL(file);
    event.target.value = "";
  };

  const handleCoverSelect = (event) => {
    const file = event.target.files?.[0];
    if (!file) return;

    if (!file.type.match("image.*")) {
      showToast?.("Please select a valid image file.", "error");
      return;
    }

    setPendingUploadType("COVER");
    setCropAspectRate(16 / 9); // 16:9 for cover
    const reader = new FileReader();
    reader.onload = () => {
      setImgSrcForCrop(reader.result);
      setCropModalOpen(true);
    };
    reader.readAsDataURL(file);
    event.target.value = "";
  };

  const handleCropComplete = async (croppedFile) => {
    const formData = new FormData();
    formData.append("file", croppedFile);

    if (pendingUploadType === "AVATAR") {
      try {
        setUploading(true);
        const response = await uploadAvatar(formData);
        const imageUrl = response.data?.result?.avatarUrl || response.data?.result;
        onUserUpdated?.({ avatar: imageUrl, avatarUrl: imageUrl });
        showToast?.("Avatar updated successfully!", "success");
      } catch (error) {
        console.error("Error uploading avatar:", error);
        showToast?.("Failed to upload image. Please try again.", "error");
      } finally {
        setUploading(false);
      }
    } else if (pendingUploadType === "COVER") {
      try {
        setUploadingCover(true);
        const response = await uploadCover(formData);
        const newCoverUrl = response.data?.result?.coverUrl || response.data?.result;
        onUserUpdated?.({ coverUrl: newCoverUrl });
        showToast?.("Cover photo updated successfully!", "success");
      } catch (error) {
        console.error("Error uploading cover photo:", error);
        showToast?.("Failed to upload cover photo. Please try again.", "error");
      } finally {
        setUploadingCover(false);
      }
    }
  };

  return {
    fileInputRef,
    coverFileInputRef,
    uploading,
    uploadingCover,
    cropModalOpen,
    imgSrcForCrop,
    cropAspectRate,
    setCropModalOpen,
    handleAvatarClick,
    handleCoverClick,
    handleFileSelect,
    handleCoverSelect,
    handleCropComplete,
  };
}
