package dev.chromastudio.core.palette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class WorldEditPresetTest {
    private static final WorldEditPreset SPHERE = new WorldEditPreset("Sphere", "//sphere", "5");

    @Test
    void theDefaultsLeaveOutOverlay() {
        assertEquals(
                List.of("//set", "//replace", "//walls", "//outline"),
                WorldEditPreset.DEFAULTS.stream().map(WorldEditPreset::name).toList());
        assertTrue(WorldEditPreset.BUILT_IN.containsAll(WorldEditPreset.DEFAULTS));
        assertTrue(new WorldEditPreset("//overlay", " //overlay ", "").isBuiltIn());
        assertFalse(new WorldEditPreset("Swap", "//replace", "").isBuiltIn());
    }

    @Test
    void aTemplateShowsWhereThePatternGoes() {
        assertEquals("//sphere <pattern> 5", SPHERE.template("<pattern>"));
        assertEquals("//set <pattern>", WorldEditPreset.DEFAULTS.getFirst().template("<pattern>"));
    }

    @Test
    void theSuggestedNameComesFromTheCommand() {
        assertEquals("Sphere 5", WorldEditPreset.suggestName("//sphere", "5"));
        assertEquals("Brush c 3 8", WorldEditPreset.suggestName("/br c", "3 8"));
        assertEquals("Brush s 4", WorldEditPreset.suggestName("//brush s", "4"));
        assertEquals("Replace diamond_block", WorldEditPreset.suggestName("//replace diamond_block", ""));
        assertEquals("//overlay", WorldEditPreset.suggestName("//overlay", ""), "a built-in command keeps its name");
        assertEquals("", WorldEditPreset.suggestName("//", ""));
    }

    @Test
    void aNameIsTakenByAnotherPresetOrABuiltInCommand() {
        assertTrue(new WorldEditPreset(" sphere ", "//sphere", "9").nameTaken(List.of(SPHERE)));
        assertFalse(new WorldEditPreset("Ball", "//sphere", "5").nameTaken(List.of(SPHERE)));
        assertTrue(new WorldEditPreset("//Set", "//sphere", "").nameTaken(List.of()));
        WorldEditPreset overlay = new WorldEditPreset("//overlay", "//overlay", "");
        assertFalse(overlay.nameTaken(List.of()), "a removed built-in can be saved again");
        assertTrue(overlay.nameTaken(List.of(overlay)));
    }

    @Test
    void savingReplacesAPresetOrAddsOneThatWasDeleted() {
        WorldEditPreset ball = new WorldEditPreset("Ball", "//sphere", "5");
        assertEquals(List.of(ball, WorldEditPreset.REPLACE), ball.in(List.of(SPHERE, WorldEditPreset.REPLACE), SPHERE));
        assertEquals(List.of(WorldEditPreset.REPLACE, ball), ball.in(List.of(WorldEditPreset.REPLACE), SPHERE));
        assertEquals(List.of(SPHERE, ball), ball.in(List.of(SPHERE), null));
    }

    @Test
    void presetsKeepTheirOrderInTheFile() {
        List<WorldEditPreset> all =
                List.of(SPHERE, WorldEditPreset.REPLACE, new WorldEditPreset("Cylinder", "/br c", "3 8"));
        assertEquals(all, WorldEditPresetCodec.fromJson(WorldEditPresetCodec.toJson(all)));
        assertEquals(List.of(), WorldEditPresetCodec.fromJson(WorldEditPresetCodec.toJson(List.of())));
    }

    @Test
    void aHandEditedFileKeepsWhatItCan() {
        assertEquals(List.of(new WorldEditPreset("Cyl 4", "//cyl", "4"), SPHERE), WorldEditPresetCodec.fromJson("""
                        {"format": 1, "extra": true, "presets": [
                          3, {}, {"name": "No command", "before": "sphere"},
                          {"name": 5, "before": "//cyl", "after": "4"},
                          {"name": "Sphere", "before": "//sphere", "after": "5"},
                          {"name": "sphere", "before": "//hsphere"}]}"""));
    }

    @Test
    void aFileOfAnotherKindIsRefused() {
        for (String json : List.of(
                "", "not json", "[]", "{}", "{\"format\": 1}", "{\"presets\": []}", "{\"format\": 2, \"presets\": []}"))
            assertThrows(IllegalArgumentException.class, () -> WorldEditPresetCodec.fromJson(json), json);
    }
}
