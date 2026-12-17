import React from "react";
import { Grid, Card, CardContent, Avatar, Typography, Box, Popover, CircularProgress } from "@mui/material";
import PeopleIcon from "@mui/icons-material/People";
import { Link } from "react-router-dom";
import { getAvatarUrl } from "@/utils/avatarUtils";
import { getMyFriendsList } from "@/features/friends/services/friendService";

export default function ProfileFriends({ user }) {
  const [anchorEl, setAnchorEl] = React.useState(null);
  const [hoveredFriend, setHoveredFriend] = React.useState(null);
  const [friends, setFriends] = React.useState(user?.friends || []);
  const [loading, setLoading] = React.useState(false);

  React.useEffect(() => {
    if (user?.friends && Array.isArray(user.friends) && user.friends.length > 0) {
      setFriends(user.friends);
      return;
    }

    let cancelled = false;
    const fetchFriends = async () => {
      try {
        setLoading(true);
        const res = await getMyFriendsList();
        const list = res?.data?.result || res?.data || [];
        if (!cancelled && Array.isArray(list) && list.length > 0) {
          setFriends(list);
        }
      } catch (err) {
        // silently fallback
      } finally {
        if (!cancelled) setLoading(false);
      }
    };

    fetchFriends();
    return () => {
      cancelled = true;
    };
  }, [user]);

  const handleHover = (event, friend) => {
    setAnchorEl(event.currentTarget);
    setHoveredFriend(friend);
  };

  const handleClose = () => {
    setAnchorEl(null);
    setHoveredFriend(null);
  };

  const open = Boolean(anchorEl);
  const id = open ? 'friend-hovercard' : undefined;

  if (loading && friends.length === 0) {
    return (
      <Box sx={{ display: "flex", justifyContent: "center", py: 6 }}>
        <CircularProgress />
      </Box>
    );
  }

  if (friends.length === 0) {
    return (
      <Card sx={{ p: 4, textAlign: "center", borderRadius: 3, boxShadow: 1 }}>
        <Box sx={{ display: "flex", flexDirection: "column", alignItems: "center", gap: 1 }}>
          <PeopleIcon sx={{ fontSize: 48, color: "text.secondary", opacity: 0.5 }} />
          <Typography variant="h6" color="text.secondary">
            No friends to display
          </Typography>
          <Typography variant="body2" color="text.secondary">
            No friends are publicly displayed.
          </Typography>
        </Box>
      </Card>
    );
  }

  return (
    <Grid container spacing={2}>
      {friends.map((f) => {
        const name = f.name || [f.firstName, f.lastName].filter(Boolean).join(" ") || f.username;;
        return (
          <Grid item xs={6} sm={4} md={3} key={f.id || f.userId}>
            <Card
              component={Link}
              to={`/u/${f.username || f.id}`}
              sx={{
                textDecoration: "none",
                display: "block",
                transition: "0.2s",
                borderRadius: 3,
                "&:hover": { transform: "translateY(-4px)", boxShadow: 3 },
              }}
            >
              <CardContent sx={{ textAlign: "center" }}>
                <Avatar src={getAvatarUrl(f.avatarUrl || f.avatar, f.gender)} sx={{ width: 80, height: 80, mx: "auto" }}>
                  {!f.avatarUrl && !f.avatar && !f.gender && name?.[0]}
                </Avatar>
                <Typography component={Link} to={`/u/${f.username || f.id}`} fontWeight="bold" sx={{ mt: 1, color: "text.primary", cursor: "pointer" }} noWrap onMouseEnter={(e) => handleHover(e, f)} onMouseLeave={handleClose}>
                  {name}
                </Typography>
              </CardContent>
            </Card>
            <Popover
              id={id}
              open={open && hoveredFriend?.id === (f.id || f.userId)}
              anchorEl={anchorEl}
              onClose={handleClose}
              anchorOrigin={{ vertical: "bottom", horizontal: "left" }}
              transformOrigin={{ vertical: "top", horizontal: "left" }}
              disableRestoreFocus
            >
              {hoveredFriend && (
                <Box sx={{ p: 2, display: "flex", alignItems: "center", gap: 1 }}>
                  <Avatar src={getAvatarUrl(hoveredFriend.avatarUrl || hoveredFriend.avatar, hoveredFriend.gender)} />
                  <Box>
                    <Typography variant="subtitle1" fontWeight="bold">
                      {hoveredFriend.name || [hoveredFriend.firstName, hoveredFriend.lastName].filter(Boolean).join(' ') || hoveredFriend.username}
                    </Typography>
                    <Typography variant="body2" color="text.secondary">
                      @{hoveredFriend.username}
                    </Typography>
                  </Box>
                </Box>
              )}
            </Popover>
          </Grid>
        );
      })}
    </Grid>
  );
}
