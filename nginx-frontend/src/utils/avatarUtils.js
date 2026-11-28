/**
 * Utility functions for avatar handling with gender-based fallback
 */

const DEFAULT_AVATARS = {
  DEFAULT: "data:image/svg+xml;charset=UTF-8,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='%238A8D91'%3E%3Cpath d='M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 3c1.66 0 3 1.34 3 3s-1.34 3-3 3-3-1.34-3-3 1.34-3 3-3zm0 14.2c-2.5 0-4.71-1.28-6-3.22.03-1.99 4-3.08 6-3.08 1.99 0 5.97 1.09 6 3.08-1.29 1.94-3.5 3.22-6 3.22z'/%3E%3C/svg%3E",
  MALE: "data:image/svg+xml;charset=UTF-8,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='%238A8D91'%3E%3Cpath d='M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 3c1.66 0 3 1.34 3 3s-1.34 3-3 3-3-1.34-3-3 1.34-3 3-3zm0 14.2c-2.5 0-4.71-1.28-6-3.22.03-1.99 4-3.08 6-3.08 1.99 0 5.97 1.09 6 3.08-1.29 1.94-3.5 3.22-6 3.22z'/%3E%3C/svg%3E",
  FEMALE: "data:image/svg+xml;charset=UTF-8,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='%238A8D91'%3E%3Cpath d='M16,15H8a5.006,5.006,0,0,0-5,5v2a1,1,0,0,0,1,1H20a1,1,0,0,0,1-1V20A5.006,5.006,0,0,0,16,15Zm3,6H5V20a3,3,0,0,1,3-3h8a3,3,0,0,1,3,3Zm-.293-10.293a1,1,0,0,0-.26-1.6C17.063,8.413,17,6.049,17,6A5,5,0,0,0,7,6c0,.024-.055,2.412-1.447,3.108a1,1,0,0,0-.26,1.6A9.735,9.735,0,0,0,12,13,9.735,9.735,0,0,0,18.707,10.707ZM9,6a3,3,0,0,1,6,0,6.716,6.716,0,0,0,1.351,3.953A8.815,8.815,0,0,1,12,11,8.816,8.816,0,0,1,7.649,9.953,6.716,6.716,0,0,0,9,6Z'/%3E%3C/svg%3E",

  OTHER: "data:image/svg+xml;charset=UTF-8,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='%238A8D91'%3E%3Cpath d='M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 3c1.66 0 3 1.34 3 3s-1.34 3-3 3-3-1.34-3-3 1.34-3 3-3zm0 14.2c-2.5 0-4.71-1.28-6-3.22.03-1.99 4-3.08 6-3.08 1.99 0 5.97 1.09 6 3.08-1.29 1.94-3.5 3.22-6 3.22z'/%3E%3C/svg%3E",
  UNKNOWN: "data:image/svg+xml;charset=UTF-8,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='%238A8D91'%3E%3Cpath d='M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 3c1.66 0 3 1.34 3 3s-1.34 3-3 3-3-1.34-3-3 1.34-3 3-3zm0 14.2c-2.5 0-4.71-1.28-6-3.22.03-1.99 4-3.08 6-3.08 1.99 0 5.97 1.09 6 3.08-1.29 1.94-3.5 3.22-6 3.22z'/%3E%3C/svg%3E"
};

/**
 * Get the appropriate avatar URL based on avatarUrl and gender
 * @param {string} avatarUrl - The user's avatar URL
 * @param {number|string} gender - The user's gender (0: UNKNOWN, 1: MALE, 2: FEMALE, 3: OTHER)
 * @returns {string} The avatar URL to display
 */
export const getAvatarUrl = (avatarUrl, gender) => {
  if (avatarUrl && avatarUrl.trim() !== '') {
    return avatarUrl;
  }

  const numericGender = Number(gender);

  switch (numericGender) {
    case 1: // MALE
      return DEFAULT_AVATARS.MALE;
    case 2: // FEMALE
      return DEFAULT_AVATARS.FEMALE;
    case 3: // OTHER
      return DEFAULT_AVATARS.OTHER;
    case 0: // UNKNOWN
    default:
      return DEFAULT_AVATARS.UNKNOWN;
  }
};

/**
 * Get the appropriate avatar URL for a user object
 * @param {Object} user - User object containing avatarUrl/avatar and gender
 * @returns {string} The avatar URL to display
 */
export const getUserAvatarUrl = (user) => {
  const avatarUrl = user?.avatarUrl || user?.avatar || '';
  const gender = user?.gender; // Có thể là 0, 1, 2, 3
  return getAvatarUrl(avatarUrl, gender);
};