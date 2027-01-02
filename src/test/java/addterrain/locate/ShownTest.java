package addterrain.locate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** /at arch and /at stack give the next one each time: what a player was shown is kept per player and kind. */
class ShownTest {
    @Test
    void keptPerPlayerAndKind() {
        LocateCommand.SHOWN.clear();
        LocateCommand.shown("a", LocateCommand.Kind.ARCH).add(LocateCommand.spot(10, -20));
        assertTrue(LocateCommand.shown("a", LocateCommand.Kind.ARCH).contains(LocateCommand.spot(10, -20)));
        assertFalse(LocateCommand.shown("b", LocateCommand.Kind.ARCH).contains(LocateCommand.spot(10, -20)), "another player starts afresh");
        assertFalse(LocateCommand.shown("a", LocateCommand.Kind.STACK).contains(LocateCommand.spot(10, -20)), "stacks apart from arches");
        assertFalse(LocateCommand.shown("a", LocateCommand.Kind.ARCH).contains(LocateCommand.spot(-20, 10)), "x and z not mixed up");
    }
}
