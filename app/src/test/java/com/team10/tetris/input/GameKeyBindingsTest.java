package com.team10.tetris.input;

import com.team10.tetris.game.GameCommand;
import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;
import java.util.EnumMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class GameKeyBindingsTest {
    @Test void mapsAllActionsAndLeavesMenusIndependent() {
        GameKeyBindings keys=new GameKeyBindings(Map.of(GameCommand.LEFT,KeyCode.A,GameCommand.RIGHT,KeyCode.D,
                GameCommand.ROTATE,KeyCode.W,GameCommand.DOWN,KeyCode.S,GameCommand.HARD_DROP,KeyCode.F,GameCommand.HOLD,KeyCode.R));
        assertEquals(GameCommand.LEFT,keys.commandFor(KeyCode.A).orElseThrow());
        assertEquals(GameCommand.RIGHT,keys.commandFor(KeyCode.D).orElseThrow());
        assertEquals(GameCommand.ROTATE,keys.commandFor(KeyCode.W).orElseThrow());
        assertEquals(GameCommand.DOWN,keys.commandFor(KeyCode.S).orElseThrow());
        assertEquals(GameCommand.HARD_DROP,keys.commandFor(KeyCode.F).orElseThrow());
        assertEquals(GameCommand.HOLD,keys.commandFor(KeyCode.R).orElseThrow(),"보관도 바꿀 수 있다");
        assertTrue(keys.commandFor(KeyCode.SPACE).isEmpty(),"바꾸면 Space는 더 이상 바로 내리기가 아니다");
        assertTrue(keys.description().contains("보관 R"));
        assertEquals(KeyCode.SPACE,GameKeyBindings.defaults().keyFor(GameCommand.HARD_DROP));
        assertEquals(KeyCode.C,GameKeyBindings.defaults().keyFor(GameCommand.HOLD));
        assertTrue(keys.commandFor(KeyCode.LEFT).isEmpty());
        assertTrue(MenuKeyBindings.defaults().commandFor(KeyCode.UP).isPresent());
        assertThrows(UnsupportedOperationException.class,()->keys.asMap().put(GameCommand.LEFT,KeyCode.Q));
    }
    @Test void rejectsMissingDuplicateReservedAndModifierKeys() {
        assertThrows(IllegalArgumentException.class,()->new GameKeyBindings(Map.of()));
        for(KeyCode key:new KeyCode[]{KeyCode.RIGHT,KeyCode.ESCAPE,KeyCode.DIGIT1,
                KeyCode.NUMPAD3,KeyCode.DIGIT4,KeyCode.NUMPAD4,KeyCode.DIGIT5,KeyCode.NUMPAD5,KeyCode.SHIFT,KeyCode.CONTROL,KeyCode.TAB,KeyCode.ENTER}) {
            var map=new EnumMap<GameCommand,KeyCode>(GameKeyBindings.defaults().asMap());map.put(GameCommand.LEFT,key);
            assertThrows(IllegalArgumentException.class,()->new GameKeyBindings(map));
        }
    }
}
