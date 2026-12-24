package dev.chromastudio.client.action;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.chromastudio.core.hotbar.CommandReplies;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class HotbarFillTest {
    private static final String REPLACED = "commands.item.entity.set.success.single";

    @Test
    void theGameStillHasEveryReply() {
        for (String key : CommandReplies.SUCCESS)
            assertTrue(Language.getInstance().has(key), key);
    }

    @Test
    void onlyAPlainSystemLineInChatIsAReply() {
        assertFalse(HotbarFill.hidesFeedback(Component.translatable(REPLACED), false), "nothing was sent");
        assertFalse(HotbarFill.hidesFeedback(Component.literal("Replaced a slot"), false));
        assertFalse(
                HotbarFill.hidesFeedback(Component.translatable(REPLACED), true),
                "a line above the hotbar is never a command's reply");
    }
}
