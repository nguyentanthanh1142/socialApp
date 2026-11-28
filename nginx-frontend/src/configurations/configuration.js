const env = window._env_ || {};
// Uu tien gia tri runtime (config.js do Docker sinh ra), roi moi toi bien luc build (VITE_*).
const pick = (runtime, build, fallback = "") => {
  const ok = (v) => typeof v === "string" && v.trim() !== "" && !v.startsWith("$");
  return ok(runtime) ? runtime : ok(build) ? build : fallback;
};

export const CONFIG = {
  API_GATEWAY: pick(env.REACT_APP_API_GATEWAY, import.meta.env.VITE_API_GATEWAY, "http://localhost:8888/api/v1"),
  SOCKET_URL: pick(env.REACT_APP_SOCKET_URL, import.meta.env.VITE_SOCKET_URL),
  CLIENT_ID: pick(env.REACT_APP_CLIENT_ID, import.meta.env.VITE_CLIENT_ID),
  AUTH_REDIRECT_URL: pick(
    env.REACT_APP_AUTH_REDIRECT_URL,
    import.meta.env.VITE_AUTH_REDIRECT_URL,
    "http://localhost:3000/authenticated"
  ),
  USE_MOCK: pick(env.REACT_APP_USE_MOCK, import.meta.env.VITE_USE_MOCK) === "true",
};

export const OAuthConfig = {
  clientId: CONFIG.CLIENT_ID,
  redirectUri: CONFIG.AUTH_REDIRECT_URL,
  authUri: "https://accounts.google.com/o/oauth2/auth",
};

export const API = {
  LOGIN: "/identity/auth/token",
  OUTBOUND_AUTHENTICATION: "/identity/auth/outbound/authentication",
  REGISTER: "/identity/auth/registration",
  RESEND_VERIFICATION: "/identity/auth/resend-verification",
  MY_INFO: "/profile/users/my-profile",
  GET_PUBLIC_INFO: "/profile/users",
  MY_POST: "/post/my-posts",
  CREATE_POST: "/post/",
  UPDATE_PROFILE: "/profile/users/my-profile",
  COMPLETE_ONBOARDING: "/profile/users/onboarding",
  CHECK_AUTH: "/identity/auth/check-auth",
  UPDATE_AVATAR: "/profile/users/avatar",
  UPDATE_COVER: "/profile/users/coverAvatar",
  SEARCH_USER: "/profile/users/search",
  MY_CONVERSATIONS: "/chat/conversations/my-conversations",
  CREATE_OR_GET_CONVERSATION: "/chat/conversations/create-or-get",
  CREATE_CONVERSATION: "/chat/conversations/create",
  CREATE_MESSAGE: "/chat/messages/create",
  GET_CONVERSATION_MESSAGES: "/chat/messages/get",
  SEND_FRIEND_REQUEST: "/relation/pending",
  RELATION_STATUS: (targetUserId) => `/relation/status/${targetUserId}`,
  BLOCK_USER: (targetUserId) => `/relation/block/${targetUserId}`,
  UNBLOCK_USER: (targetUserId) => `/relation/unblock/${targetUserId}`,
  UNFRIEND_USER: (targetUserId) => `/relation/unfriend/${targetUserId}`,
  CANCEL_FRIEND_REQUEST: (targetUserId) => `/relation/cancel/${targetUserId}`,
  MY_FRIEND_REQUESTS: "/relation/my-friend-requests",
  ACCEPT_FRIENDS: (targetUserId) => `/relation/accept/${targetUserId}`,
  REFUSE_FRIEND: (targetUserId) => `/relation/refuse/${targetUserId}`,
  MY_FRIENDS: "/relation/my-friends",
  FRIENDS_SUGGESTION: "/relation/friends-suggestion",
  DISMISS_SUGGESTION: (targetUserId) => `/relation/dismiss-suggestion/${targetUserId}`,
  MY_FEED: "/feed/my-feed",
  MARK_READ_POST: "/feed/read",
  UPDATE_CHECKPOINT: "/feed/checkpoint",
  UPDATE_POST_IMAGES: "/profile/users/avatar",
  LIKE_POST: (postId) => `/post/${postId}/like`,
  POST_DETAIL: (postId) => `/post/${postId}`,
  UPDATE_POST: (postId) => `/post/${postId}`,
  DELETE_POST: (postId) => `/post/${postId}`,
  UPDATE_POST_PRIVACY: (postId) => `/post/${postId}/privacy`,
  GET_POSTS_BY_USERNAME: (username) => `/post/${username}/posts`,
  MY_NOTIFICATIONS: "/notification/notifications",
  UNREAD_NOTIFICATION_COUNT: "/notification/unread-count",
  READ_ALL_NOTIFICATIONS: "/notification/mark-as-read",
  GET_LIST_CONTACT_RELATION: "/relation/contact",
  PRESENCE_BATCH: "/ws/presence/batch",
  GET_MEDIA_PROFILE: (ownerId) => `/media/profile/${ownerId}`,

  COMMENTS_BY_POST: (postId) => `/post/comments/post/${postId}`,
  GET_REPLIES: (commentId) => `/post/comments/${commentId}/replies`,
  CREATE_COMMENT: "/post/comments",
  UPDATE_COMMENT: (commentId) => `/post/comments/${commentId}`,
  DELETE_COMMENT: (commentId) => `/post/comments/${commentId}`,
  LIKE_COMMENT: (commentId) => `/post/comments/${commentId}/like`,

  ADMIN: {
    LOGIN: "/admin/auth/login",
    LOGOUT: "/admin/auth/logout",
    CHECK_AUTH: "/admin/auth/check-auth",
    DASHBOARD_STATS: "/admin/api/stats",
    USERS: "/admin/api/users",
    BAN_USER: (userId) => `/admin/api/users/${userId}/ban`,
    UNBAN_USER: (userId) => `/admin/api/users/${userId}/unban`,
    POSTS: "/admin/api/posts",
    DELETE_POST: (postId) => `/admin/api/posts/${postId}`,
    AUDIT_LOGS: "/admin/api/recent-audits",
  },
};

