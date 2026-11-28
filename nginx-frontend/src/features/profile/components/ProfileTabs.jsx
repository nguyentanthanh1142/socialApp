import { Tabs, Tab, Box } from "@mui/material";

export default function ProfileTabs({ tab, setTab, tabs }) {
  const handleChange = (e, newValue) => {
    setTab(newValue);
  };

  const defaultTabs = [
    { label: "Posts" },
    { label: "Friends" },
    { label: "Photos" },
  ];

  const tabList = tabs || defaultTabs;

  return (
    <Box
      sx={{
        mt: 1,
        bgcolor: "background.paper",
        borderRadius: 3,
        border: "1px solid",
        borderColor: "divider",
        px: 1,
      }}
    >
      <Tabs value={tab} onChange={handleChange} variant="scrollable" scrollButtons="auto">
        {tabList.map((item, idx) => (
          <Tab
            key={idx}
            label={item.label}
            icon={item.icon}
            iconPosition={item.icon ? (item.iconPosition || "start") : undefined}
          />
        ))}
      </Tabs>
    </Box>
  );
}
