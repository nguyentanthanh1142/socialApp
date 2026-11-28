import React from "react";

const LazyAdminDashboard = React.lazy(() =>
  import("../features/admin/pages/Dashboard")
);

export default LazyAdminDashboard;
