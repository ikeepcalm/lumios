package dev.ua.ikeepcalm.lumios.telegram.interactions.callbacks.queues;

import dev.ua.ikeepcalm.lumios.database.entities.queue.SimpleQueue;
import dev.ua.ikeepcalm.lumios.database.entities.queue.SimpleUser;
import dev.ua.ikeepcalm.lumios.database.entities.reverence.LumiosChat;
import dev.ua.ikeepcalm.lumios.database.entities.reverence.LumiosUser;
import dev.ua.ikeepcalm.lumios.telegram.core.annotations.BotCallback;
import dev.ua.ikeepcalm.lumios.telegram.core.shortcuts.ServicesShortcut;
import dev.ua.ikeepcalm.lumios.telegram.core.shortcuts.interfaces.Interaction;
import dev.ua.ikeepcalm.lumios.telegram.interactions.commands.queues.SwapCommand;
import dev.ua.ikeepcalm.lumios.telegram.utils.QueueUpdateUtil;
import dev.ua.ikeepcalm.lumios.telegram.utils.markup.QueueMarkupUtil;
import dev.ua.ikeepcalm.lumios.telegram.wrappers.EditMessage;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.message.Message;

@Component
@BotCallback(startsWith = "swap:")
public class SwapCallback extends ServicesShortcut implements Interaction {

    @Override
    public void fireInteraction(CallbackQuery callback, LumiosUser user, LumiosChat chat) {
        String[] parts = callback.getData().split(":");
        boolean accepted = parts[1].equals("y");
        long requesterId = Long.parseLong(parts[2]);
        long targetId = Long.parseLong(parts[3]);
        long clickerId = callback.getFrom().getId();

        if (clickerId != targetId && (accepted || clickerId != requesterId)) {
            telegramClient.sendAnswerCallbackQuery(translationService.getMessage("queue.swap.not_yours", chat), callback.getId());
            return;
        }

        Message confirmation = (Message) callback.getMessage();
        if (!accepted) {
            closeConfirmation(confirmation, translationService.getMessage("queue.swap.declined", chat));
            telegramClient.sendAnswerCallbackQuery(translationService.getMessage("queue.swap.declined", chat), callback.getId());
            return;
        }

        SimpleQueue queue = confirmation.getReplyToMessage() == null ? null
                : SwapCommand.findQueue(queueService.findAllSimpleByChatId(confirmation.getChatId()), confirmation.getReplyToMessage().getMessageId()).orElse(null);
        SimpleUser requester = queue == null ? null : find(queue, requesterId);
        SimpleUser target = queue == null ? null : find(queue, targetId);
        if (requester == null || target == null) {
            closeConfirmation(confirmation, translationService.getMessage("queue.swap.expired", chat));
            telegramClient.sendAnswerCallbackQuery(translationService.getMessage("queue.swap.expired", chat), callback.getId());
            return;
        }

        // Swap who sits in the rows rather than the rows themselves: the list has no order column,
        // so its order is the row order and reordering the Java list would not persist.
        String name = requester.getName();
        String username = requester.getUsername();
        requester.setName(target.getName());
        requester.setUsername(target.getUsername());
        requester.setAccountId(targetId);
        target.setName(name);
        target.setUsername(username);
        target.setAccountId(requesterId);

        queueService.save(queue);
        telegramClient.sendEditMessage(QueueUpdateUtil.updateMessage(confirmation.getChatId(), queue));
        closeConfirmation(confirmation, translationService.getMessage("queue.swap.success", chat));
        telegramClient.sendAnswerCallbackQuery(translationService.getMessage("queue.swap.success", chat), callback.getId());
        if (queue.getContents().getFirst() == requester || queue.getContents().getFirst() == target) {
            telegramClient.sendTextMessage(QueueMarkupUtil.createNotification(confirmation.getChatId(), queue, chat, translationService));
        }
    }

    private SimpleUser find(SimpleQueue queue, long accountId) {
        return queue.getContents().stream().filter(u -> u.getAccountId() == accountId).findFirst().orElse(null);
    }

    private void closeConfirmation(Message confirmation, String text) {
        EditMessage edit = new EditMessage();
        edit.setChatId(confirmation.getChatId());
        edit.setMessageId(confirmation.getMessageId());
        edit.setText(text);
        telegramClient.sendEditMessage(edit);
    }
}
