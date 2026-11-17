import { Card, Tabs, Tab } from "@mui/material";
import ArticleIcon from "@mui/icons-material/Article";
import CollectionsIcon from "@mui/icons-material/Collections";
import EditIcon from "@mui/icons-material/Edit";

/**
 * Thanh điều hướng tab của trang Profile (My Posts / Photos / Edit Profile).
 *
 * @param {number}   tabValue    - Index tab đang active
 * @param {Function} onTabChange - (event, newValue) => void
 */
export default function ProfileTabNav({ tabValue, onTabChange }) {
  return (
    <Card
      sx={{
        boxShadow: 1,
        borderRadius: 3,
        overflow: "hidden",
        mb: 3,
        border: "1px solid",
        borderColor: "divider",
      }}
    >
      <Tabs
        value={tabValue}
        onChange={onTabChange}
        variant="scrollable"
        scrollButtons="auto"
        sx={{ bgcolor: "#fff", px: 1 }}
      >
        <Tab icon={<ArticleIcon />} iconPosition="start" label="My Posts" />
        <Tab icon={<CollectionsIcon />} iconPosition="start" label="Photos" />
        <Tab icon={<EditIcon />} iconPosition="start" label="Edit Profile" />
      </Tabs>
    </Card>
  );
}
