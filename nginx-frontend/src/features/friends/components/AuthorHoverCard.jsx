import React, { useState, useEffect } from "react";
import { Box, Avatar, Typography, Button, Divider } from "@mui/material";
import ChatIcon from "@mui/icons-material/Chat";
import PersonAddIcon from "@mui/icons-material/PersonAdd";
import PersonIcon from "@mui/icons-material/Person";
import {
    getRelationshipStatus,
    sendFriendsRequest,
    cancelFriendRequestByTarget,
    acceptFriendByTarget,
    unfriendUser
} from "@/services/friendService";

export default function AuthorHoverCard({ userId, initialData = {}, onNavigate }) {
    const [loading, setLoading] = useState(true);
    const [relationData, setRelationData] = useState({
        status: initialData.status || "NONE",
        isIssuer: initialData.isIssuer || false,
        coverUrl: initialData.coverUrl || null,
        bio: initialData.bio || null,
        mutualFriendsCount: initialData.mutualFriendsCount || 0,
        name: initialData.name || initialData.authorName || "User",
        avatarUrl: initialData.avatarUrl || initialData.avatar || "",
    });

    useEffect(() => {
        let isMounted = true;
        const fetchRelationStatus = async () => {
            if (!userId) {
                setLoading(false);
                return;
            }
            try {
                setLoading(true);
                const res = await getRelationshipStatus(userId);
                const data = res?.data?.result || res?.data || res;

                if (isMounted && data) {
                    setRelationData((prev) => ({
                        ...prev,
                        status: data.status || "NONE",
                        isIssuer: Boolean(data.isIssuer),
                        coverUrl: data.coverUrl || prev.coverUrl,
                        bio: data.bio || prev.bio,
                        mutualFriendsCount: data.mutualFriendsCount || 0,
                        name: data.fullName || data.name || prev.name,
                        avatarUrl: data.avatarUrl || prev.avatarUrl,
                    }));
                }
            } catch (err) {
                console.error("Failed to fetch relationship status for hover card:", err);
            } finally {
                if (isMounted) setLoading(false);
            }
        };

        fetchRelationStatus();

        return () => {
            isMounted = false;
        };
    }, [userId]);

    const handleMessageClick = (e) => {
        e.stopPropagation();
        if (userId) {
            onNavigate(`/chat?userId=${userId}`);
        } else {
            onNavigate("/chat");
        }
    };

    const handleFriendActionClick = async (e) => {
        e.stopPropagation();
        try {
            if (relationData.status === "NONE") {
                await sendFriendsRequest(userId);
                setRelationData((prev) => ({ ...prev, status: "PENDING", isIssuer: true }));
            } else if (relationData.status === "PENDING") {
                if (relationData.isIssuer) {
                    await cancelFriendRequestByTarget(userId);
                    setRelationData((prev) => ({ ...prev, status: "NONE", isIssuer: false }));
                } else {
                    await acceptFriendByTarget(userId);
                    setRelationData((prev) => ({ ...prev, status: "ACCEPTED" }));
                }
            } else if (relationData.status === "ACCEPTED") {
                await unfriendUser(userId);
                setRelationData((prev) => ({ ...prev, status: "NONE" }));
            }
        } catch (error) {
            console.error("Failed to perform friend action:", error);
        }
    };

    const handleCardClick = (e) => {
        e.stopPropagation();
        if (userId) onNavigate(`/u/${userId}`);
    };

    const getButtonConfig = () => {
        if (relationData.status === "ACCEPTED") {
            return { label: "Bạn bè", icon: PersonIcon, variant: "outlined" };
        }
        if (relationData.status === "PENDING") {
            return relationData.isIssuer
                ? { label: "Đã gửi lời mời", icon: PersonAddIcon, variant: "outlined" }
                : { label: "Chấp nhận", icon: PersonAddIcon, variant: "contained" };
        }
        return { label: "Thêm bạn bè", icon: PersonAddIcon, variant: "contained" };
    };

    const btnConfig = getButtonConfig();
    const FriendIcon = btnConfig.icon;
    const mutualText = relationData.mutualFriendsCount > 0
        ? `${relationData.mutualFriendsCount} bạn chung`
        : "Người dùng Social Network";

    return (
        <Box
            sx={{
                width: 300,
                borderRadius: 3,
                overflow: "hidden",
                bgcolor: "background.paper",
                boxShadow: "0 8px 32px rgba(0,0,0,0.18)",
            }}
            onClick={(e) => e.stopPropagation()}
        >
            <Box
                sx={{
                    height: 105,
                    background: relationData.coverUrl
                        ? `url(${relationData.coverUrl}) center/cover no-repeat`
                        : "linear-gradient(135deg, #1877f2 0%, #42b7fd 50%, #a78bfa 100%)",
                    position: "relative",
                }}
            />

            <Box sx={{ px: 2, pb: 0 }}>
                <Avatar
                    src={relationData.avatarUrl}
                    alt={relationData.name}
                    onClick={handleCardClick}
                    sx={{
                        width: 64,
                        height: 64,
                        mt: "-32px",
                        border: "3px solid white",
                        cursor: "pointer",
                        boxShadow: "0 2px 8px rgba(0,0,0,0.18)",
                        transition: "transform 0.2s",
                        "&:hover": { transform: "scale(1.07)" },
                    }}
                >
                    {relationData.name?.[0]}
                </Avatar>

                <Box sx={{ mt: 1, mb: 1.5 }}>
                    <Typography
                        fontWeight={700}
                        fontSize="1rem"
                        onClick={handleCardClick}
                        sx={{
                            cursor: "pointer",
                            lineHeight: 1.25,
                            "&:hover": { textDecoration: "underline" },
                        }}
                    >
                        {relationData.name}
                    </Typography>

                    <Typography
                        variant="caption"
                        color="text.secondary"
                        sx={{ display: "block", mt: 0.25 }}
                    >
                        {mutualText}
                    </Typography>

                    {relationData.bio && (
                        <Typography
                            variant="body2"
                            color="text.secondary"
                            sx={{
                                mt: 0.75,
                                fontSize: "0.82rem",
                                lineHeight: 1.45,
                                display: "-webkit-box",
                                WebkitLineClamp: 2,
                                WebkitBoxOrient: "vertical",
                                overflow: "hidden",
                            }}
                        >
                            {relationData.bio}
                        </Typography>
                    )}
                </Box>

                <Divider sx={{ mb: 1.5 }} />

                <Box sx={{ display: "flex", gap: 1, pb: 2 }}>
                    <Button
                        variant="contained"
                        size="small"
                        startIcon={<ChatIcon sx={{ fontSize: 16 }} />}
                        onClick={handleMessageClick}
                        sx={{
                            flex: 1,
                            textTransform: "none",
                            fontWeight: 600,
                            fontSize: "0.82rem",
                            borderRadius: 2,
                            bgcolor: "#1877f2",
                            "&:hover": { bgcolor: "#166fe5" },
                            py: 0.75,
                        }}
                    >
                        Nhắn tin
                    </Button>

                    <Button
                        variant={btnConfig.variant}
                        size="small"
                        disabled={loading}
                        startIcon={<FriendIcon sx={{ fontSize: 16 }} />}
                        onClick={handleFriendActionClick}
                        sx={{
                            flex: 1,
                            textTransform: "none",
                            fontWeight: 600,
                            fontSize: "0.82rem",
                            borderRadius: 2,
                            ...(relationData.status === "NONE"
                                ? {
                                    bgcolor: "#e7f3ff",
                                    color: "#1877f2",
                                    boxShadow: "none",
                                    "&:hover": { bgcolor: "#d0e8ff" },
                                }
                                : relationData.status === "PENDING"
                                    ? {
                                        borderColor: "#ccc",
                                        color: "text.secondary",
                                    }
                                    : {
                                        borderColor: "#1877f2",
                                        color: "#1877f2",
                                    }),
                            py: 0.75,
                        }}
                    >
                        {loading ? "Đang tải..." : btnConfig.label}
                    </Button>
                </Box>
            </Box>
        </Box>
    );
}