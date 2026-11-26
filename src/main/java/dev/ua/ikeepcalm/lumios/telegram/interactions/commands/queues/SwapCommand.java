package dev.ua.ikeepcalm.lumios.telegram.interactions.commands.queues;

import dev.ua.ikeepcalm.lumios.database.entities.queue.SimpleQueue;
import dev.ua.ikeepcalm.lumios.database.entities.queue.SimpleUser;
import dev.ua.ikeepcalm.lumios.database.entities.reverence.LumiosChat;
import dev.ua.ikeepcalm.lumios.database.entities.reverence.LumiosUser;
import dev.ua.ikeepcalm.lumios.telegram.core.annotations.BotCommand;
import dev.ua.ikeepcalm.lumios.telegram.core.shortcuts.ServicesShortcut;
import dev.ua.ikeepcalm.lumios.telegram.core.shortcuts.interfaces.Interaction;
import dev.ua.ikeepcalm.lumios.telegram.utils.MessageFormatter;
import dev.ua.ikeepcalm.lumios.telegram.wrappers.TextMessage;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.methods.ParseMode;
import org.telegram.telegrambots.meta.api.objects.MessageEntity;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardRow;

import java.util.List;
import java.util.Optional;

@Component
@BotCommand(command = "swap")
public class SwapCommand extends ServicesShortcut implements Interaction {

    @Override
    public void fireInteraction(Update update, LumiosUser user, LumiosChat chat) {
        Message message = update.getMessage();
        if (message.getReplyToMessage() == null) {
            sendMessage(MessageFormatter.formatWarningMessage(translationService.getMessage("queue.swap.reply_required", chat)), message);
            return;
        }

        Optional<SimpleQueue> queue = findQueue(queueService.findAllSimpleByChatId(message.getChatId()), message.getReplyToMessage().getMessageId());
        if (queue.isEmpty()) {
            sendMessage(MessageFormatter.formatWarningMessage(translationService.getMessage("queue.restore.not_simple", chat)), message);
            return;
        }
        List<SimpleUser> contents = queue.get().getContents();

        SimpleUser requester = contents.stream().filter(u -> u.getAccountId().equals(message.getFrom().getId())).findFirst().orElse(null);
        if (requester == null) {
            sendMessage(MessageFormatter.formatWarningMessage(translationService.getMessage("queue.swap.not_in_queue", chat)), message);
            return;
        }

        SimpleUser target = findTarget(message, contents);
        if (target == null) {
            sendMessage(MessageFormatter.formatWarningMessage(translationService.getMessage("queue.swap.target_not_found", chat)), message);
            return;
        }
        if (target.equals(requester)) {
            sendMessage(MessageFormatter.formatWarningMessage(translationService.getMessage("queue.swap.self", chat)), message);
            return;
        }

        String data = requester.getAccountId() + ":" + target.getAccountId();
        InlineKeyboardButton accept = new InlineKeyboardButton("Accept ✅");
        accept.setCallbackData("swap:y:" + data);
        InlineKeyboardButton decline = new InlineKeyboardButton("Decline ❌");
        decline.setCallbackData("swap:n:" + data);
        InlineKeyboardRow row = new InlineKeyboardRow();
        row.add(accept);
        row.add(decline);

        TextMessage confirmation = new TextMessage();
        confirmation.setChatId(message.getChatId());
        // Replies to the queue message so the callback can find the queue from it.
        confirmation.setMessageId(queue.get().getMessageId());
        confirmation.setParseMode(ParseMode.MARKDOWN);
        confirmation.setText(translationService.getMessage("queue.swap.request", chat,
                MessageFormatter.formatMentionLink(target.getName(), target.getAccountId()),
                MessageFormatter.formatMentionLink(requester.getName(), requester.getAccountId()),
                String.valueOf(contents.indexOf(requester) + 1),
                String.valueOf(contents.indexOf(target) + 1)));
        confirmation.setReplyKeyboard(new InlineKeyboardMarkup(List.of(row)));
        sendMessage(confirmation, message);
    }

    public static Optional<SimpleQueue> findQueue(List<SimpleQueue> queues, int messageId) {
        return queues.stream().filter(q -> q.getMessageId() == messageId).findFirst();
    }

    private SimpleUser findTarget(Message message, List<SimpleUser> contents) {
        for (MessageEntity entity : Optional.ofNullable(message.getEntities()).orElse(List.of())) {
            if ("text_mention".equals(entity.getType()) && entity.getUser() != null) {
                return contents.stream().filter(u -> u.getAccountId().equals(entity.getUser().getId())).findFirst().orElse(null);
            }
            if ("mention".equals(entity.getType())) {
                String username = message.getText().substring(entity.getOffset() + 1, entity.getOffset() + entity.getLength());
                return contents.stream().filter(u -> username.equalsIgnoreCase(u.getUsername())).findFirst().orElse(null);
            }
        }
        return null;
    }
}
