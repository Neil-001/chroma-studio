package dev.chromastudio.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import dev.chromastudio.client.export.ExportCommand;
import dev.chromastudio.client.index.TestIndex;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.commands.suggestions.AskServer;
import net.minecraft.commands.suggestions.CustomSuggestion;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class ChromaCommandTest {
    private static final Predicate<String> BLOCKS =
            Set.of("minecraft:oak_planks", "minecraft:stone", "create:andesite_casing", "odd:facade")::contains;

    @Test
    void aColourIsSixOrThreeHexDigits() {
        assertEquals(0xFF8800, ChromaCommand.parse("#ff8800", BLOCKS));
        assertEquals(0xFF8800, ChromaCommand.parse(" #FF8800 ", BLOCKS));
        assertEquals(0xFF8800, ChromaCommand.parse("ff8800", BLOCKS));
        assertEquals(0xFF8800, ChromaCommand.parse("#f80", BLOCKS));
        assertEquals(0, ChromaCommand.parse("#000000", BLOCKS));
    }

    @Test
    void aBlockIsItsIdWithMinecraftAssumed() {
        assertEquals("minecraft:oak_planks", ChromaCommand.parse("oak_planks", BLOCKS));
        assertEquals("minecraft:stone", ChromaCommand.parse("minecraft:stone", BLOCKS));
        assertEquals("create:andesite_casing", ChromaCommand.parse("Create:Andesite_Casing", BLOCKS));
    }

    @Test
    void aBlockWinsOverAColourUnlessThereIsAHash() {
        Predicate<String> withFacade = id -> id.equals("minecraft:facade");
        assertEquals("minecraft:facade", ChromaCommand.parse("facade", withFacade));
        assertEquals(0xFACADE, ChromaCommand.parse("#facade", withFacade));
        assertEquals(0xFACADE, ChromaCommand.parse("facade", BLOCKS));
    }

    @Test
    void anythingElseSaysWhy() {
        assertInstanceOf(Component.class, ChromaCommand.parse("#ff88", BLOCKS));
        assertInstanceOf(Component.class, ChromaCommand.parse("#oak_planks", BLOCKS));
        assertInstanceOf(Component.class, ChromaCommand.parse("no_such_block", BLOCKS));
        assertInstanceOf(Component.class, ChromaCommand.parse("two words", BLOCKS));
        assertInstanceOf(Component.class, ChromaCommand.parse("", BLOCKS));
    }

    @Test
    void suggestionsUnwrapWithoutAskingTheServer() {
        ExportCommand.register();
        try {
            List<SuggestionProvider<Object>> found = new ArrayList<>();
            collect(ChromaCommand.build().build(), found);
            assertFalse(found.isEmpty());
            for (SuggestionProvider<Object> provider : found)
                assertNotSame(
                        AskServer.TYPE,
                        CustomSuggestion.unwrapOrThrow(provider).serializable().type());
        } finally {
            ChromaCommand.SUBCOMMANDS.removeLast();
        }
    }

    private static CommandDispatcher<Object> everyCommand() {
        TestIndex.loadGame();
        List<ChromaCommand.Subcommand> before = List.copyOf(ChromaCommand.SUBCOMMANDS);
        try {
            ExportCommand.register();
            ChromaCommand.SUBCOMMANDS.add(new ChromaCommand.Subcommand() {
                @Override
                public <S> void attach(LiteralArgumentBuilder<S> root) {
                    for (String name : List.of("debug", "capture", "axiom"))
                        root.then(LiteralArgumentBuilder.<S>literal(name).executes(_ -> 7));
                }
            });
            CommandDispatcher<Object> dispatcher = new CommandDispatcher<>();
            dispatcher.register(ChromaCommand.build());
            return dispatcher;
        } finally {
            ChromaCommand.SUBCOMMANDS.clear();
            ChromaCommand.SUBCOMMANDS.addAll(before);
        }
    }

    @Test
    void noInputFitsBothATargetAndASubcommand() {
        List<String> clashes = new ArrayList<>();
        everyCommand()
                .findAmbiguities((_, child, sibling, inputs) ->
                        clashes.add(child.getName() + " and " + sibling.getName() + " take " + inputs));
        assertEquals(List.of(), clashes);
    }

    @Test
    void aWrongTargetIsRefusedWhereItIsTyped() throws Exception {
        CommandDispatcher<Object> dispatcher = everyCommand();
        assertEquals(7, dispatcher.execute("chroma debug", this));
        CommandSyntaxException refused =
                assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("chroma no_such_block", this));
        assertEquals(7, refused.getCursor());
        assertTrue(refused.getRawMessage().getString().contains("no_such_block")
                || refused.getRawMessage().getString().contains("unknown_block"));
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("chroma oak_planks stone", this));
        assertTrue(dispatcher.parse("chroma #f80", this).getExceptions().isEmpty());
        List<String> offered =
                dispatcher.getCompletionSuggestions(dispatcher.parse("chroma warped_pl", this)).get().getList().stream()
                        .map(Suggestion::getText)
                        .toList();
        assertEquals(List.of("minecraft:warped_planks"), offered);
    }

    private static void collect(CommandNode<Object> node, List<SuggestionProvider<Object>> found) {
        if (node instanceof ArgumentCommandNode<Object, ?> argument && argument.getCustomSuggestions() != null)
            found.add(argument.getCustomSuggestions());
        for (CommandNode<Object> child : node.getChildren()) collect(child, found);
    }
}
