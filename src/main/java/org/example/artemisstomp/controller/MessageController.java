package org.example.artemisstomp.controller;

import java.security.Principal;
import java.util.UUID;

import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.messaging.simp.annotation.SubscribeMapping;
import org.springframework.stereotype.Controller;

@Controller
public class MessageController {

    private final SimpMessagingTemplate messaging;

    public MessageController(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    @SubscribeMapping("/identity")
    public String identity(Principal user) {
        return user.getName();
    }

    @MessageMapping("/chat.group")
    @SendTo("/topic/chat")
    public ChatMessage group(Incoming input, Principal user) {
        return new ChatMessage(user.getName(), null, validatedText(input));
    }

    @MessageMapping("/chat.private")
    public void privateMessage(Incoming input, Principal user) {
        String text = validatedText(input);
        String recipient = input.recipient();
        if (recipient == null || recipient.length() != 36) {
            throw new IllegalArgumentException("请输入有效的收件人聊天 ID。");
        }
        try {
            recipient = UUID.fromString(recipient).toString();
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("请输入有效的收件人聊天 ID。", ex);
        }
        var message = new ChatMessage(user.getName(), recipient, text);
        messaging.convertAndSendToUser(recipient, "/topic/private", message);
        if (!recipient.equals(user.getName())) {
            messaging.convertAndSendToUser(user.getName(), "/topic/private", message);
        }
    }

    private String validatedText(Incoming input) {
        if (input.text() == null || input.text().isBlank() || input.text().length() > 1000) {
            throw new IllegalArgumentException("请输入 1 至 1000 个字符的消息。");
        }
        return input.text();
    }

    @MessageExceptionHandler(IllegalArgumentException.class)
    @SendToUser(value = "/topic/errors", broadcast = false)
    public String invalidMessage(IllegalArgumentException error) {
        return error.getMessage();
    }

    public record Incoming(String recipient, String text) {}
    public record ChatMessage(String sender, String recipient, String text) {}
}
