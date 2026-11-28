import httpClient from "@/api/httpClient";
import { API } from "@/configurations/configuration";
import { getCurrentUserId } from "@/features/auth/services/authenticationService";

export function buildParticipantsHash(targetUserId) {
    const currentUserId = getCurrentUserId();
    if (!currentUserId || !targetUserId) return null;
    return [String(currentUserId), String(targetUserId)].sort().join("-");
}

const executeApi = async (operation, request) => {
    try {
        return await request();
    } catch (error) {
        console.warn(`[friendService] ${operation} failed`, error);
        throw error;
    }
};

export const getMyFriendsList = async () =>
    executeApi("getMyFriendsList", () => httpClient.get(API.MY_FRIENDS));

export const getMyFriendRequest = async () =>
    executeApi("getMyFriendRequest", () => httpClient.get(API.MY_FRIEND_REQUESTS));

export const getFriendsSuggestion = async () =>
    executeApi("getFriendsSuggestion", () => httpClient.get(API.FRIENDS_SUGGESTION));

export const sendFriendsRequest = async (friendId) =>
    executeApi("sendFriendsRequest", () => httpClient.post(API.SEND_FRIEND_REQUEST, {
        status: "PENDING",
        participantIds: [friendId],
    }));

export const acceptFriend = async (relationId) =>
    executeApi("acceptFriend", () => httpClient.put(typeof API.ACCEPT_FRIENDS === "function" ? API.ACCEPT_FRIENDS(relationId) : `${API.ACCEPT_FRIENDS}/${relationId}`, {}));

export const deleteFriendRequest = async (id) =>
    executeApi("deleteFriendRequest", () => httpClient.put(typeof API.REFUSE_FRIEND === "function" ? API.REFUSE_FRIEND(id) : `${API.REFUSE_FRIEND}/${id}`, {}));

export const getListContactRelation = async ({ page = 0, size = 10 }) =>
    executeApi("getListContactRelation", () => httpClient.get(`${API.GET_LIST_CONTACT_RELATION}?page=${page}&size=${size}`));

export const sendBatchFriendRequests = async (friendIds) =>
    executeApi("sendBatchFriendRequests", () => httpClient.post(API.SEND_FRIEND_REQUEST, {
        status: "PENDING",
        participantIds: friendIds,
    }));

export const getRelationshipStatus = async (targetUserId) =>
    executeApi("getRelationshipStatus", () => httpClient.get(API.RELATION_STATUS(targetUserId)));

export const acceptFriendByTarget = async (targetUserId) =>
    executeApi("acceptFriendByTarget", () => httpClient.put(typeof API.ACCEPT_FRIENDS === "function" ? API.ACCEPT_FRIENDS(targetUserId) : `${API.ACCEPT_FRIENDS}/${targetUserId}`, {}));

export const rejectFriendByTarget = async (targetUserId) =>
    executeApi("rejectFriendByTarget", () => httpClient.put(typeof API.REFUSE_FRIEND === "function" ? API.REFUSE_FRIEND(targetUserId) : `${API.REFUSE_FRIEND}/${targetUserId}`, {}));

export const cancelFriendRequestByTarget = async (targetUserId) =>
    executeApi("cancelFriendRequestByTarget", () => httpClient.post(API.CANCEL_FRIEND_REQUEST(targetUserId)));

export const unfriendUser = async (targetUserId) =>
    executeApi("unfriendUser", () => httpClient.post(API.UNFRIEND_USER(targetUserId)));

export const blockUser = async (targetUserId) =>
    executeApi("blockUser", () => httpClient.post(typeof API.BLOCK_USER === "function" ? API.BLOCK_USER(targetUserId) : `${API.BLOCK_USER}/${targetUserId}`));

export const unblockUser = async (targetUserId) =>
    executeApi("unblockUser", () => httpClient.post(API.UNBLOCK_USER(targetUserId)));

export const dismissSugestion = async (targetUserId) => executeApi("dismissSugestion", () => httpClient.delete(API.DISMISS_SUGGESTION(targetUserId)));
