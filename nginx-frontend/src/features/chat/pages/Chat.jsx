import React, { useState, useEffect, useCallback, useMemo } from "react";
import { Card } from "@mui/material";
import Scene from "@/components/Scene";
import SideMenu from "@/components/header/SideMenu";
import ConversationList from "../components/ConversationList";
import ChatWindow from "../components/ChatWindow";
import { useChat } from "@/providers/ChatProvider";
import usePageTitle from "@/hooks/usePageTitle";

const EMPTY_MESSAGES = [];

export default function Chat() {
  usePageTitle("Messages");

  const [message, setMessage] = useState("");
  const [newChatAnchorEl, setNewChatAnchorEl] = useState(null);
  const [selectedConversation, setSelectedConversation] = useState(null);
  const [messageError, setMessageError] = useState(null);
  const [loading] = useState(false);
  const [error] = useState(null);

  const {
    conversations = [],
    messagesMap = {},
    loadConversations,
    loadMessages,
    startConversation,
    sendMessage,
    markConversationOpened,
    markConversationClosed,
  } = useChat();

  const handleNewChatClick = useCallback((event) => {
    setNewChatAnchorEl(event.currentTarget);
  }, []);

  const handleCloseNewChat = useCallback(() => {
    setNewChatAnchorEl(null);
  }, []);

  // Tạo hoặc chọn conversation mới thông qua hàm từ Provider
  const handleSelectNewChatUser = useCallback(
    async (user) => {
      try {
        setMessageError(null);
        const newConversation = await startConversation(user.userId);
        if (newConversation) {
          setSelectedConversation(newConversation);
        }
      } catch (err) {
        console.error("Failed to create conversation:", err);
        setMessageError("Unable to start a new conversation right now.");
      }
    },
    [startConversation]
  );

  // Tự động chọn cuộc hội thoại đầu tiên nếu chưa chọn gì
  useEffect(() => {
    if (conversations.length > 0 && !selectedConversation) {
      setSelectedConversation(conversations[0]);
    }
  }, [conversations, selectedConversation]);

  const selectedConversationId = selectedConversation?.id;

  // Load tin nhắn và join room khi đổi cuộc hội thoại
  useEffect(() => {
    if (!selectedConversationId) return undefined;

    loadMessages(selectedConversationId);
    markConversationOpened(selectedConversationId);

    return () => {
      markConversationClosed(selectedConversationId);
    };
  }, [selectedConversationId, loadMessages, markConversationOpened, markConversationClosed]);

  // Gửi tin nhắn
  const handleSendMessage = useCallback(async () => {
    if (!message.trim() || !selectedConversationId) return;
    const textToSend = message;
    setMessage("");

    try {
      await sendMessage(selectedConversationId, textToSend);
    } catch (err) {
      console.error("Failed to send message:", err);
      setMessageError("Unable to send the message right now.");
    }
  }, [message, selectedConversationId, sendMessage]);

  const currentMessages = useMemo(
    () => (selectedConversationId ? messagesMap[selectedConversationId] || EMPTY_MESSAGES : EMPTY_MESSAGES),
    [messagesMap, selectedConversationId]
  );

  return (
    <Scene sideMenu={<SideMenu />}>
      <Card
        sx={{
          width: "100%",
          height: "calc(100vh - 64px)",
          maxHeight: "100%",
          display: "flex",
          flexDirection: "row",
          mb: "-64px",
          overflow: "hidden",
        }}
      >
        <ConversationList
          conversations={conversations}
          selectedConversation={selectedConversation}
          onSelectConversation={setSelectedConversation}
          loading={loading}
          error={error}
          onRefresh={loadConversations}
          newChatAnchorEl={newChatAnchorEl}
          onNewChatClick={handleNewChatClick}
          onCloseNewChat={handleCloseNewChat}
          onSelectNewChatUser={handleSelectNewChatUser}
        />

        <ChatWindow
          selectedConversation={selectedConversation}
          messages={currentMessages}
          message={message}
          setMessage={setMessage}
          onSendMessage={handleSendMessage}
          messageError={messageError}
        />
      </Card>
    </Scene>
  );
}