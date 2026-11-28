import React from "react";
import "./Spinner.css";

const Spinner = ({
  size = "md",
  label,
  fullPage = false,
  fullHeight = size === "lg",
  className = "",
  style,
}) => {
  const overlayClass = [
    "spinner-overlay",
    fullPage ? "spinner-overlay--fullpage" : "",
    fullHeight && !fullPage ? "spinner-overlay--fullheight" : "",
    className,
  ]
    .filter(Boolean)
    .join(" ");

  const ringClass = ["spinner-ring", `spinner-ring--${size}`]
    .filter(Boolean)
    .join(" ");

  return (
    <div className={overlayClass} style={style} role="status" aria-live="polite">
      <div className={ringClass} aria-hidden="true" />
      {label && <span className="spinner-label">{label}</span>}
      {!label && <span className="sr-only">Loading…</span>}
    </div>
  );
};

export default Spinner;
