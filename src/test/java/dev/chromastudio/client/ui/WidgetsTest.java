package dev.chromastudio.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class WidgetsTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aCyclerStepsOnFromTheValueItOpensWith() {
        List<String> chosen = new ArrayList<>();
        CycleButton<String> cycler = new Widgets()
                .cycler(0, 0, 60, null, List.of("list", "grid", "mixes"), "grid", Component::literal, chosen::add);
        cycler.mouseScrolled(0, 0, 0, -1);
        assertEquals("mixes", cycler.getValue());
        assertEquals(List.of("mixes"), chosen);
    }
}
