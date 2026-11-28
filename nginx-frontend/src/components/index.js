// src/components/index.js
//
// Barrel export for shared UI primitives.
// Import from this file instead of individual component paths so that
// internal file moves never require consumers to update their imports.

export { default as Spinner } from "./Spinner";
export { default as ErrorBanner } from "./ErrorBanner";

export { default as AuthorHoverCard } from "../features/friends/components/AuthorHoverCard";
export { default as ImageCropModal } from "../features/profile/components/ImageCropModal";
