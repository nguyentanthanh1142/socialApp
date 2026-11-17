import React from "react";
import { Box, Button, Typography } from "@mui/material";

/**
 * Bat loi xay ra luc render (component nem exception) de khong bi trang trang.
 * Khong bat loi trong event handler hay promise/axios - nhung cho do dung try/catch.
 */
export default class ErrorBoundary extends React.Component {
  state = { hasError: false };

  static getDerivedStateFromError() {
    return { hasError: true };
  }

  componentDidCatch(error, info) {
    console.error("[ErrorBoundary]", error, info?.componentStack);
  }

  handleReload = () => {
    this.setState({ hasError: false });
    window.location.reload();
  };

  render() {
    if (!this.state.hasError) {
      return this.props.children;
    }

    return (
      <Box
        sx={{
          minHeight: "100vh",
          display: "flex",
          flexDirection: "column",
          alignItems: "center",
          justifyContent: "center",
          gap: 2,
          p: 3,
          textAlign: "center",
        }}
      >
        <Typography variant="h5" fontWeight={700}>
          Something went wrong
        </Typography>
        <Typography color="text.secondary">
          An unexpected error occurred. Please reload the page and try again.
        </Typography>
        <Button variant="contained" onClick={this.handleReload}>
          Reload
        </Button>
      </Box>
    );
  }
}
