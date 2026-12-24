package dev.chromastudio.client;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class TargetArgument implements ArgumentType<Object> {
    @Override
    public Object parse(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        while (reader.canRead() && !Character.isWhitespace(reader.peek())) reader.skip();
        Object target = ChromaCommand.parse(
                reader.getString().substring(start, reader.getCursor()),
                id -> BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse(id)));
        if (!(target instanceof Component problem)) return target;
        reader.setCursor(start);
        throw new SimpleCommandExceptionType(problem).createWithContext(reader);
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggestResource(BuiltInRegistries.BLOCK.keySet(), builder);
    }

    @Override
    public Collection<String> getExamples() {
        return List.of("oak_planks", "minecraft:stone", "#ff8800");
    }
}
