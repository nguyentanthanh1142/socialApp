import httpClient from "@/api/httpClient";
import { API } from "@/configurations/configuration";
import { getMockCommentsByPostId } from "@/shared/mockData";

const USE_MOCK = window._env_?.REACT_APP_USE_MOCK === "true";

const executeApi = async (operation, request, fallback) => {
  if (USE_MOCK) {
    return fallback ? fallback() : Promise.reject(new Error("Mock not available"));
  }

  try {
    return await request();
  } catch (error) {
    console.warn(`[commentService] ${operation} failed`, error);
    if (fallback) {
      try {
        return fallback();
      } catch (fbError) {
        throw error;
      }
    }
    throw error;
  }
};

/**
 * Lấy danh sách bình luận gốc của bài viết theo trang (page = 0, size = 10)
 */
export const getCommentsByPost = async (postId, page = 0, size = 10) =>
  executeApi(
    "getCommentsByPost",
    () =>
      httpClient.get(API.COMMENTS_BY_POST(postId), {
        params: { page, size },
      }),
    () => getMockCommentsByPostId(postId, page + 1, size)
  );

/**
 * Lấy danh sách câu trả lời (replies) của một bình luận
 */
export const getRepliesByComment = async (commentId, page = 0, size = 10) =>
  executeApi(
    "getRepliesByComment",
    () =>
      httpClient.get(API.GET_REPLIES(commentId), {
        params: { page, size },
      }),
    () => ({ data: { result: [] } })
  );

/**
 * Tạo bình luận mới hoặc phản hồi bình luận
 * Hỗ trợ tải lên tối đa duy nhất 1 video hoặc ảnh qua FormData
 */
export const createComment = async ({ postId, content = "", parentId = null, file = null }) => {
  const formData = new FormData();
  formData.append("postId", postId);
  if (content !== undefined && content !== null) {
    formData.append("content", content);
  }
  if (parentId) {
    formData.append("parentId", parentId);
  }
  if (file) {
    formData.append("file", file, file.name);
  }

  return executeApi(
    "createComment",
    () =>
      httpClient.post(API.CREATE_COMMENT, formData, {
        headers: { "Content-Type": "multipart/form-data" },
        timeout: 60000,
      }),
    () => ({
      data: {
        result: {
          id: `mock-${Date.now()}`,
          postId,
          content,
          parentId,
          createDate: new Date().toISOString(),
          likeCount: 0,
          likes: [],
          replyCount: 0,
        },
      },
    })
  );
};

/**
 * Chỉnh sửa nội dung bình luận
 */
export const updateComment = async (commentId, content) =>
  executeApi(
    "updateComment",
    () => httpClient.put(API.UPDATE_COMMENT(commentId), { content }),
    () => ({ data: { result: { id: commentId, content } } })
  );

/**
 * Xóa bình luận
 */
export const deleteComment = async (commentId) =>
  executeApi(
    "deleteComment",
    () => httpClient.delete(API.DELETE_COMMENT(commentId)),
    () => ({ data: { result: "Comment deleted" } })
  );

/**
 * Thích hoặc bỏ thích bình luận
 */
export const toggleLikeComment = async (commentId) =>
  executeApi(
    "toggleLikeComment",
    () => httpClient.post(API.LIKE_COMMENT(commentId), {}),
    () => ({ data: { result: true } })
  );

