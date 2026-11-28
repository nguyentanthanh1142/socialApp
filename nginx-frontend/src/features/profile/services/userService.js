import httpClient from "@/api/httpClient";
import { API } from "@/configurations/configuration";

const executeApi = async (operation, request) => {
    try {
        return await request();
    } catch (error) {
        console.warn(`[userService] ${operation} failed`, error);
        throw error;
    }
};

export const getMyInfo = async () =>
    executeApi("getMyInfo", () => httpClient.get(API.MY_INFO));

export const getProfile = async (username) =>
    executeApi("getProfile", () => httpClient.get(`${API.GET_PUBLIC_INFO}/${username}`));

export const getPostsByUsername = async (username, checkpoint = null, size = 10) => {
    const params = {};
    if (checkpoint !== null && checkpoint !== undefined) {
        params.checkpoint = checkpoint;
    }
    if (size) {
        params.size = size;
    }
    return executeApi("getPostsByUsername", () =>
        httpClient.get(API.GET_POSTS_BY_USERNAME(username), { params })
    );
};

export const updateProfile = async (profileData) =>
    executeApi("updateProfile", () => httpClient.put(API.UPDATE_PROFILE, profileData, {
        headers: {
            "Content-Type": "application/json",
        },
    }));

export const uploadAvatar = async (formData) =>
    executeApi("uploadAvatar", () => httpClient.put(API.UPDATE_AVATAR, formData, {
        headers: {
            "Content-Type": "multipart/form-data",
        },
        timeout: 60000,
    }));

export const uploadCover = async (formData) =>
    executeApi("uploadCover", () => httpClient.put(API.UPDATE_COVER, formData, {
        headers: {
            "Content-Type": "multipart/form-data",
        },
        timeout: 60000,
    }));

export const search = async (keyword) =>
    executeApi("search", () => httpClient.get(
        API.SEARCH_USER,
        {
            params: { keyword: keyword },
        }
    ));