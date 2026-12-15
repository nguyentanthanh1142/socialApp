import {
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import { useLocation } from "react-router-dom";
import { useSocket } from "./SocketProvider";
import { isSocketBlockedPath } from "../services/socketService";
import {
  createOrGetConversation,
  createMessage,
  getMessages,
  getMyConversations,
} from "../features/chat/services/chatService";
import { isAuthenticated } from "../features/auth/services/authenticationService";
import { AuthContext } from "../context/AuthContext";
import { ChatContext } from "../context/ChatContext";

const filterUnique = (list) => {
  const uniqueMap = new Map();
  list.forEach((item) => {
    if (item?.id) {
      uniqueMap.set(item.id, item);
    }
  });
  return Array.from(uniqueMap.values());
};

export const ChatProvider = ({ children }) => {
  const { pathname } = useLocation();
  const { subscribe, emit, connected } = useSocket();
  const authContext = useContext(AuthContext);
  const isAuth = Boolean(authContext?.isAuthenticated);
  const canUseChat = isAuth && !isSocketBlockedPath(pathname);

  const [messagesMap, setMessagesMap] = useState({});
  const [conversations, setConversations] = useState([]);

  // Khởi tạo openedConversationIds từ localStorage
  const [openedConversationIds, setOpenedConversationIds] = useState(() => {
    try {
      const saved = localStorage.getItem("opened_conversations");
      return saved ? JSON.parse(saved) : [];
    } catch (e) {
      return [];
    }
  });

  const [typingMap, setTypingMap] = useState({});

  const openedIdsRef = useRef(openedConversationIds);
  const conversationsRef = useRef(conversations);
  const messagesMapRef = useRef(messagesMap);
  const connectedRef = useRef(connected);
  const canUseChatRef = useRef(canUseChat);
  const loadingMessagesRef = useRef(new Set());

  connectedRef.current = connected;
  canUseChatRef.current = canUseChat;

  useEffect(() => {
    openedIdsRef.current = openedConversationIds;
    try {
      localStorage.setItem(
        "opened_conversations",
        JSON.stringify(openedConversationIds)
      );
    } catch (e) {
      console.error("Failed to save opened conversations to localStorage", e);
    }
  }, [openedConversationIds]);

  useEffect(() => {
    conversationsRef.current = conversations;
  }, [conversations]);

  useEffect(() => {
    messagesMapRef.current = messagesMap;
  }, [messagesMap]);

  // Join all opened rooms whenever socket connects or reconnects on an allowed route
  useEffect(() => {
    if (!connected || !canUseChat) return;

    const currentOpened = openedIdsRef.current;
    if (currentOpened && currentOpened.length > 0) {
      currentOpened.forEach((conversationId) => {
        if (conversationId) {
          emit("join_room", { conversationId });
        }
      });
    }
  }, [connected, canUseChat, emit]);

  // Xử lý khi có tin nhắn đến từ Socket
  const handleIncomingMessage = useCallback((rawEvent) => {
    let event = rawEvent;
    if (typeof rawEvent === "string") {
      try {
        event = JSON.parse(rawEvent);
      } catch (e) {
        return;
      }
    }

    const { conversationId, payload } = event || {};
    if (!conversationId || !payload) return;

    setMessagesMap((previous) => {
      const currentList = previous[conversationId] || [];
      const exists = currentList.some((msg) => msg.id === payload.id);
      if (exists) return previous;

      const updatedMessages = [
        ...currentList,
        {
          id: payload.id,
          message: payload.content,
          sender: {
            id: payload.sender?.id,
            avatar: payload.sender?.avatarUrl,
            name: payload.sender?.name || "Unknown",
          },
          me: payload.me,
          createdDate: payload.createdDate,
        },
      ];
      return {
        ...previous,
        [conversationId]: updatedMessages,
      };
    });

    setConversations((previous) => {
      let changed = false;
      const updated = previous.map((conversation) => {
        if (conversation.id === conversationId) {
          changed = true;
          const isOpened = openedIdsRef.current.includes(conversationId);
          return {
            ...conversation,
            lastMessage: payload.content,
            lastTimestamp: payload.createdDate,
            unread: isOpened || payload.me ? 0 : (conversation.unread || 0) + 1,
          };
        }
        return conversation;
      });
      return changed ? filterUnique(updated) : previous;
    });
  }, []);

  const loadConversations = useCallback(async () => {
    if (!isAuthenticated()) return;

    try {
      const response = await getMyConversations();
      const listConversations = response?.data?.result || [];
      const formatted = listConversations.map((conversation) => ({
        ...conversation,
        unread: conversation.unread || 0,
      }));
      setConversations(filterUnique(formatted));
    } catch (err) {
      console.error("Error loading conversations:", err);
    }
  }, []);

  useEffect(() => {
    if (canUseChat) {
      loadConversations();
    } else if (!isAuth && !isAuthenticated()) {
      setConversations([]);
      setMessagesMap({});
      setTypingMap({});
      setOpenedConversationIds([]);
      loadingMessagesRef.current.clear();
      try {
        localStorage.removeItem("opened_conversations");
      } catch (e) {
        // Bỏ qua lỗi lưu trữ trình duyệt
      }
    }
  }, [canUseChat, isAuth, loadConversations]);

  const loadMessages = useCallback(async (conversationId) => {
    if (!conversationId) return;
    if (loadingMessagesRef.current.has(conversationId)) return;
    if (messagesMapRef.current[conversationId]) return;

    loadingMessagesRef.current.add(conversationId);
    try {
      const response = await getMessages(conversationId);
      const sorted =
        response?.data?.result?.sort(
          (left, right) =>
            new Date(left.createdDate) - new Date(right.createdDate)
        ) || [];

      setMessagesMap((previous) => ({
        ...previous,
        [conversationId]: sorted,
      }));
    } catch (err) {
      const status = err?.response?.status;
      const errorCode = err?.response?.data?.code;
      if (status === 404 || errorCode === 1009) {
        setMessagesMap((previous) => ({
          ...previous,
          [conversationId]: [],
        }));
      }
    } finally {
      loadingMessagesRef.current.delete(conversationId);
    }
  }, []);

  const markConversationOpened = useCallback(
    (conversationId) => {
      if (!conversationId) return;

      if (connectedRef.current && canUseChatRef.current) {
        emit("join_room", { conversationId });
      }

      setOpenedConversationIds((previous) =>
        previous.includes(conversationId)
          ? previous
          : [...previous, conversationId]
      );

      setConversations((previous) =>
        previous.map((conversation) =>
          conversation.id === conversationId
            ? { ...conversation, unread: 0 }
            : conversation
        )
      );
    },
    [emit]
  );

  const markConversationClosed = useCallback((conversationId) => {
    if (!conversationId) return;
    setOpenedConversationIds((previous) =>
      previous.filter((id) => id !== conversationId)
    );
  }, []);

  const startConversation = useCallback(async (userId) => {
    try {
      const response = await createOrGetConversation({
        type: "DIRECT",
        participantIds: [userId],
      });

      const newConversation = response?.data?.result;
      if (newConversation) {
        setConversations((previous) =>
          filterUnique([newConversation, ...previous])
        );
      }
      return newConversation;
    } catch (err) {
      console.error("Failed to start conversation:", err);
      throw err;
    }
  }, []);

  const sendMessageToConversation = useCallback(
    async (conversationId, content) => {
      if (!content?.trim() || !conversationId) return;

      try {
        const response = await createMessage({
          conversationId,
          message: content,
        });

        const sentMessage = response?.data?.result;

        if (sentMessage) {
          setConversations((previous) => {
            const updated = previous.map((conversation) => {
              if (conversation.id === conversationId) {
                return {
                  ...conversation,
                  lastMessage: sentMessage.message,
                  lastTimestamp: sentMessage.createdDate,
                };
              }
              return conversation;
            });
            return filterUnique(updated);
          });
        }

        return sentMessage;
      } catch (err) {
        console.error("Failed to send message to conversation:", err);
        throw err;
      }
    },
    []
  );

  const sendMessageToUser = useCallback(
    async (userId, content) => {
      if (!content?.trim() || !userId) return;

      let conversationId = null;

      const existingByParticipant = conversationsRef.current.find((c) => {
        if (c.type === "DIRECT" && c.participants) {
          return c.participants.some(
            (p) => String(p.userId || p.id) === String(userId)
          );
        }
        return false;
      });

      if (existingByParticipant) {
        conversationId = existingByParticipant.id;
      } else {
        try {
          const response = await createOrGetConversation({
            type: "DIRECT",
            participantIds: [userId],
          });

          const newConversation = response?.data?.result;
          if (!newConversation?.id) {
            throw new Error("Unable to get or create conversation");
          }

          conversationId = newConversation.id;
          setConversations((previous) =>
            filterUnique([newConversation, ...previous])
          );
        } catch (err) {
          console.error("Failed to get or create conversation for user:", err);
          throw err;
        }
      }

      return await sendMessageToConversation(conversationId, content);
    },
    [sendMessageToConversation]
  );

  useEffect(() => {
    const unsubscribe = subscribe("chat_message", handleIncomingMessage);
    return () => {
      if (typeof unsubscribe === "function") unsubscribe();
    };
  }, [subscribe, handleIncomingMessage]);

  const handleIncomingTyping = useCallback((rawEvent) => {
    let event = rawEvent;
    if (typeof rawEvent === "string") {
      try {
        event = JSON.parse(rawEvent);
      } catch (e) {
        return;
      }
    }

    const { conversationId, isTyping } = event || {};
    if (!conversationId) return;

    setTypingMap((prev) => {
      if (prev[conversationId] === isTyping) return prev;
      return {
        ...prev,
        [conversationId]: isTyping,
      };
    });
  }, []);

  useEffect(() => {
    const unsubscribeTyping = subscribe("user_typing", handleIncomingTyping);
    return () => {
      if (typeof unsubscribeTyping === "function") unsubscribeTyping();
    };
  }, [subscribe, handleIncomingTyping]);

  const sendTyping = useCallback(
    (conversationId, isTyping) => {
      if (
        connectedRef.current &&
        canUseChatRef.current &&
        typeof emit === "function"
      ) {
        emit("typing_start", { conversationId, isTyping });
      }
    },
    [emit]
  );

  const value = useMemo(
    () => ({
      messagesMap,
      conversations,
      openedConversationIds,
      typingMap,
      loadConversations,
      loadMessages,
      startConversation,
      sendMessageToConversation,
      sendMessage: sendMessageToConversation,
      sendMessageToUser,
      markConversationOpened,
      markConversationClosed,
      sendTyping,
      setOpenedConversationIds,
      setConversations,
      setMessagesMap,
    }),
    [
      messagesMap,
      conversations,
      openedConversationIds,
      typingMap,
      loadConversations,
      loadMessages,
      startConversation,
      sendMessageToConversation,
      sendMessageToUser,
      markConversationOpened,
      markConversationClosed,
      sendTyping,
    ]
  );

  return <ChatContext.Provider value={value}>{children}</ChatContext.Provider>;
};

export const useChat = () => {
  const context = useContext(ChatContext);
  if (!context) {
    throw new Error("useChat must be used inside ChatProvider");
  }
  return context;
};